package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ui.CelestraThemeLook
import com.example.ui.components.CelestraCompactOrbBar
import com.example.ui.components.CelestraIntelligenceOrb
import com.example.ui.components.CelestraLiveVoiceHud
import com.example.ui.components.CelestraSettingsDialog
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import com.example.data.remote.CloudControlPhase
import com.example.data.remote.GlobalControlSyncState
import com.example.ui.components.CelestraV6UnifiedScreen
import com.example.util.CelestraImageOutputProcessor
import com.example.util.CelestraOrbState
import com.example.util.CelestraV6UnifiedHelper
import com.example.util.CelestraVoiceProfile
import com.example.util.EmotionTone
import com.example.util.LaughterStyle
import com.example.util.V6BubbleMessage
import com.example.util.V6UnifiedStore
import com.example.util.VoiceSettingsState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("CELESTRA AI", appName)
  }

  @Test
  fun `celestra orb renders all 7 states smoothly`() {
    val states = CelestraOrbState.entries
    assertEquals(7, states.size)

    var tappedCount = 0
    composeTestRule.setContent {
      androidx.compose.foundation.layout.Column {
        states.forEach { state ->
          CelestraIntelligenceOrb(
            orbState = state,
            audioLevel = 0.65f,
            onTapOrb = { tappedCount++ }
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    val nodes = composeTestRule.onAllNodes(androidx.compose.ui.test.hasTestTag("celestra_orb_canvas"))
    assertEquals(7, nodes.fetchSemanticsNodes().size)
    nodes[0].performClick()
    assertEquals(1, tappedCount)
  }

  @Test
  fun `celestra live voice hud displays controls transcripts and triggers actions`() {
    var interrupted = false
    var laughed = false
    var ended = false

    composeTestRule.setContent {
      CelestraLiveVoiceHud(
        orbState = CelestraOrbState.LAUGHING,
        audioLevel = 0.72f,
        activeEmotion = EmotionTone.HUMOUR,
        activeLaughterStyle = LaughterStyle.NATURAL_GIGGLE,
        voiceSettings = VoiceSettingsState(),
        liveUserTranscript = "Tell me something funny",
        liveAssistantTranscript = "Wait until you hear what happened next!",
        liveVoiceError = null,
        isDarkTheme = true,
        onInterruptSpeech = { interrupted = true },
        onRetryLive = {},
        onEndConversation = { ended = true },
        onVolumeChange = {},
        onPreviewLaugh = { laughed = true },
        onShareCameraFrame = {},
        onOpenVoiceSettings = {}
      )
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("celestra_live_voice_hud").assertIsDisplayed()
    composeTestRule.onNodeWithTag("celestra_orb_canvas").assertIsDisplayed()
    composeTestRule.onNodeWithTag("celestra_orb_state_badge")
      .assertIsDisplayed()
      .assertTextContains("CELESTRA", substring = true)
      .assertTextContains("Natural Giggle", substring = true)
    assertEquals(0, composeTestRule.onAllNodes(hasTestTag("live_voice_selector_row")).fetchSemanticsNodes().size)
    assertEquals(0, composeTestRule.onAllNodes(hasTestTag("live_voice_chip_orion")).fetchSemanticsNodes().size)
    composeTestRule.onNodeWithTag("live_transcript_card").assertIsDisplayed()
    composeTestRule.onNodeWithText("You: Tell me something funny").assertIsDisplayed()
    composeTestRule.onNodeWithTag("live_orb_volume_slider").assertIsDisplayed()
    composeTestRule.onNodeWithTag("live_orb_camera_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("live_orb_interrupt_button").performClick()
    composeTestRule.onNodeWithTag("live_orb_laugh_button").performClick()
    composeTestRule.onNodeWithTag("live_orb_end_button").performClick()

    assertTrue(interrupted)
    assertTrue(laughed)
    assertTrue(ended)
  }

  @Test
  fun `celestra live voice hud error state renders retry recovery button`() {
    var retried = false
    composeTestRule.setContent {
      CelestraLiveVoiceHud(
        orbState = CelestraOrbState.ERROR,
        audioLevel = 0f,
        activeEmotion = EmotionTone.SERIOUSNESS,
        activeLaughterStyle = null,
        voiceSettings = VoiceSettingsState(),
        liveUserTranscript = "",
        liveAssistantTranscript = "",
        liveVoiceError = "Live connection dropped. Tap Reconnect to continue.",
        isDarkTheme = true,
        onInterruptSpeech = {},
        onRetryLive = { retried = true },
        onEndConversation = {},
        onVolumeChange = {},
        onPreviewLaugh = {},
        onShareCameraFrame = {},
        onOpenVoiceSettings = {}
      )
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("live_error_retry_button")
      .assertIsDisplayed()
      .performClick()
    assertTrue(retried)
  }

  @Test
  fun `celestra compact orb bar toggles live mode and interrupts speaking`() {
    var toggledLive = false
    var stopped = false

    composeTestRule.setContent {
      CelestraCompactOrbBar(
        orbState = CelestraOrbState.SPEAKING,
        audioLevel = 0.5f,
        voiceSettings = VoiceSettingsState(),
        isLiveActive = false,
        isDarkTheme = false,
        onToggleLiveConversation = { toggledLive = true },
        onInterruptSpeech = { stopped = true },
        onOpenVoiceSettings = {}
      )
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("celestra_compact_orb_bar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("compact_orb_stop_button").performClick()
    composeTestRule.onNodeWithTag("live_orb_mic_button").performClick()
    assertTrue(stopped)
    assertTrue(toggledLive)
  }

  @Test
  fun `celestra settings dialog shows unified v4 voice without competing selectors and keeps other settings`() {
    var previewed = false
    var clearedMemory = false

    composeTestRule.setContent {
      CelestraSettingsDialog(
        themeLook = CelestraThemeLook.IPHONE_17,
        defaultAppEnabled = false,
        isDefaultAssistantActive = false,
        speakerEnabled = true,
        offlineModeEnabled = false,
        fireworksEnabled = true,
        voiceSettingsState = VoiceSettingsState(
          userPreferenceNotes = listOf("Prefer warm unified voice")
        ),
        onSelectThemeLook = {},
        onToggleDefaultApp = {},
        onLaunchSetDefaultAssistant = {},
        onPreviewSignatureVoice = { previewed = true },
        onClearPersonalityMemory = { clearedMemory = true },
        onToggleSpeaker = {},
        onToggleOfflineMode = {},
        onToggleFireworks = {},
        onClearChat = {},
        onOpenCybersecurity = {},
        onDismiss = {}
      )
    }

    composeTestRule.waitForIdle()
    // Competing voice pickers and erased offline style labels must NOT exist
    listOf(
      "Offline Fallback Voice Style",
      "Baby Voice",
      "Robot Voice",
      "Gentle Nice Calm Slow Female Voice",
      "Gentle Nice Calm Slow Male Voice",
      "Teenage Nice Calm Understanding Female Voice",
      "Teenage Nice Calm Understanding Male Voice"
    ).forEach { erasedLabel ->
      assertEquals(0, composeTestRule.onAllNodes(hasText(erasedLabel)).fetchSemanticsNodes().size)
    }
    listOf("aura", "nova", "calm", "classic", "celestra_live", "orion").forEach { legacyKey ->
      assertEquals(0, composeTestRule.onAllNodes(hasTestTag("voice_profile_$legacyKey")).fetchSemanticsNodes().size)
    }

    // Single CELESTRA Unified Voice (v4.0) + existing settings must render and work
    composeTestRule.onNodeWithTag("voice_identity_unified_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("CELESTRA — Unified Human Voice").assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_preview_unified").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("settings_humour_switch").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_laughter_switch").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_memory_consent_switch").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_speaker_switch").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_offline_mode_switch").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_clear_personality_memory").performScrollTo().performClick()

    assertTrue(previewed)
    assertTrue(clearedMemory)
  }

  @Test
  fun `global control 2_0 settings card renders and refreshes`() {
    var refreshed = false

    composeTestRule.setContent {
      CelestraSettingsDialog(
        themeLook = CelestraThemeLook.DARK,
        defaultAppEnabled = false,
        isDefaultAssistantActive = false,
        speakerEnabled = true,
        offlineModeEnabled = false,
        fireworksEnabled = true,
        globalControlState = GlobalControlSyncState(
          phase = CloudControlPhase.GLOBAL_SHUTDOWN,
          cloudOnline = false,
          reason = "Global emergency shutdown by Creator",
          installationId = "android-test-01",
          syncedInstallationCount = 2
        ),
        isCreatorMode = true,
        onRefreshCloudControl = { refreshed = true },
        onSelectThemeLook = {},
        onToggleDefaultApp = {},
        onLaunchSetDefaultAssistant = {},
        onToggleSpeaker = {},
        onToggleOfflineMode = {},
        onToggleFireworks = {},
        onClearChat = {},
        onOpenCybersecurity = {},
        onDismiss = {}
      )
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_global_control_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Switch: GLOBAL SHUTDOWN ACTIVE • Mode: Creator").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_refresh_cloud_control").performScrollTo().performClick()
    assertTrue(refreshed)
  }

  @Test
  fun `celestra chat glass UI renders hero composer and global shutdown banner`() {
    composeTestRule.setContent {
      CelestraV6UnifiedScreen(
        store = V6UnifiedStore(),
        isTyping = false,
        isListeningVoice = false,
        googleOrLocalName = "Jude",
        isCreatorMode = false,
        isDarkTheme = false,
        globalControlState = GlobalControlSyncState(
          phase = CloudControlPhase.GLOBAL_SHUTDOWN,
          cloudOnline = false,
          reason = "Global emergency shutdown active"
        ),
        onSendMessage = {},
        onSendImage = { _, _ -> },
        onStartVoiceInput = {}
      )
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("CELESTRA AI").assertIsDisplayed()
    composeTestRule.onNodeWithText("Ask away, Celestra!").assertIsDisplayed()
    composeTestRule.onNodeWithText("Your Quantum AI Assistant").assertIsDisplayed()
    composeTestRule.onNodeWithTag("v6_chat_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("v6_live_wave_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("v6_global_shutdown_banner").assertIsDisplayed()
  }

  @Test
  fun `v6 chat renders preparing and generating image states`() {
    val store = V6UnifiedStore(
      chats = listOf(
        V6BubbleMessage(
          who = "ai",
          text = "Preparing image...",
          cardKind = CelestraV6UnifiedHelper.CARD_IMAGE,
          imageGenState = CelestraImageOutputProcessor.STATE_PREPARING,
          mediaPrompt = "Batman in Gotham",
          time = 1001L
        ),
        V6BubbleMessage(
          who = "ai",
          text = "Generating image...",
          cardKind = CelestraV6UnifiedHelper.CARD_IMAGE,
          imageGenState = CelestraImageOutputProcessor.STATE_GENERATING,
          mediaPrompt = "Neon cyber eagle",
          time = 1002L
        )
      )
    )

    composeTestRule.setContent {
      CelestraV6UnifiedScreen(
        store = store,
        isTyping = false,
        isListeningVoice = false,
        googleOrLocalName = "Jude",
        isCreatorMode = false,
        isDarkTheme = true,
        onSendMessage = {},
        onSendImage = { _, _ -> },
        onStartVoiceInput = {}
      )
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("v6_image_state_generating").assertIsDisplayed()
    composeTestRule.onNodeWithTag("v6_image_state_preparing").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `v6 chat renders base64 generated image without leaking raw syntax`() {
    val bmp = android.graphics.Bitmap.createBitmap(32, 32, android.graphics.Bitmap.Config.ARGB_8888)
    bmp.eraseColor(android.graphics.Color.CYAN)
    val baos = java.io.ByteArrayOutputStream()
    bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, baos)
    val validPngDataUri = "data:image/png;base64," + java.util.Base64.getEncoder().encodeToString(baos.toByteArray())
    val store = V6UnifiedStore(
      chats = listOf(
        V6BubbleMessage(
          who = "ai",
          text = "Here is Batman! ![Batman]($validPngDataUri)",
          cardKind = CelestraV6UnifiedHelper.CARD_IMAGE,
          imageUri = validPngDataUri,
          imageGenState = CelestraImageOutputProcessor.STATE_SUCCESS,
          imageMimeType = "image/png",
          mediaPrompt = "Batman",
          time = 1003L
        )
      )
    )

    composeTestRule.setContent {
      CelestraV6UnifiedScreen(
        store = store,
        isTyping = false,
        isListeningVoice = false,
        googleOrLocalName = "Jude",
        isCreatorMode = false,
        isDarkTheme = true,
        onSendMessage = {},
        onSendImage = { _, _ -> },
        onStartVoiceInput = {}
      )
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("v6_chat_rendered_image").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("v6_image_state_success").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("v6_image_save_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("v6_image_edit_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("v6_image_animate_button").performScrollTo().assertIsDisplayed()

    // Ensure raw Markdown / Base64 strings are never shown as plain text
    assertEquals(0, composeTestRule.onAllNodes(hasText("data:image/png;base64", substring = true)).fetchSemanticsNodes().size)
    assertEquals(0, composeTestRule.onAllNodes(hasText("![Batman]", substring = true)).fetchSemanticsNodes().size)
  }

  @Test
  fun `v6 chat failed image renders error state and triggers retry callback`() {
    var retriedBubbleTime = -1L
    var retriedPrompt = ""
    val store = V6UnifiedStore(
      chats = listOf(
        V6BubbleMessage(
          who = "ai",
          text = "Image generation failed: Model quota exceeded.",
          cardKind = CelestraV6UnifiedHelper.CARD_IMAGE,
          imageGenState = CelestraImageOutputProcessor.STATE_FAILED,
          imageErrorMessage = "Model quota exceeded. Please try again.",
          mediaPrompt = "Batman in neon rain",
          time = 2025L
        )
      )
    )

    composeTestRule.setContent {
      CelestraV6UnifiedScreen(
        store = store,
        isTyping = false,
        isListeningVoice = false,
        googleOrLocalName = "Jude",
        isCreatorMode = false,
        isDarkTheme = false,
        onRetryImageGeneration = { time, prompt ->
          retriedBubbleTime = time
          retriedPrompt = prompt
        },
        onSendMessage = {},
        onSendImage = { _, _ -> },
        onStartVoiceInput = {}
      )
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("v6_image_state_failed").assertIsDisplayed()
    composeTestRule.onNodeWithText("Image generation failed").assertIsDisplayed()
    composeTestRule.onNodeWithTag("v6_retry_image_button")
      .assertIsDisplayed()
      .performClick()

    assertEquals(2025L, retriedBubbleTime)
    assertEquals("Batman in neon rain", retriedPrompt)
  }

  @Test
  fun `v6 chat failed video renders error state and triggers retry callback`() {
    var retriedBubbleTime = -1L
    var retriedPrompt = ""
    val store = V6UnifiedStore(
      chats = listOf(
        V6BubbleMessage(
          who = "ai",
          text = "Video generation failed for \"Ocean Sunset\".",
          cardKind = CelestraV6UnifiedHelper.CARD_VIDEO,
          cardTitle = "Video generation failed",
          cardBody = "Ocean Sunset",
          videoGenState = CelestraImageOutputProcessor.STATE_FAILED,
          videoErrorMessage = "Video MP4 encoding failed. Tap Retry Video.",
          mediaPrompt = "Ocean Sunset",
          time = 3030L
        )
      )
    )

    composeTestRule.setContent {
      CelestraV6UnifiedScreen(
        store = store,
        isTyping = false,
        isListeningVoice = false,
        googleOrLocalName = "Jude",
        isCreatorMode = false,
        isDarkTheme = true,
        onRetryVideoGeneration = { time, prompt ->
          retriedBubbleTime = time
          retriedPrompt = prompt
        },
        onSendMessage = {},
        onSendImage = { _, _ -> },
        onStartVoiceInput = {}
      )
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("v6_video_state_failed").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("v6_retry_video_button")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()

    assertEquals(3030L, retriedBubbleTime)
    assertEquals("Ocean Sunset", retriedPrompt)
  }

  @Test
  fun `v6 screen renders christmas snow lights banner and new year countdown banner`() {
    var chimePlayed = false
    composeTestRule.setContent {
      CelestraV6UnifiedScreen(
        store = V6UnifiedStore(),
        isTyping = false,
        isListeningVoice = false,
        googleOrLocalName = "Jude",
        isCreatorMode = false,
        isDarkTheme = true,
        festiveEffectiveMode = com.example.ui.components.FestiveThemeMode.CHRISTMAS,
        festiveBannerDismissed = false,
        onPlayChristmasChime = { chimePlayed = true },
        activeLanguageBadge = "Urhobo (Okpe)",
        onSendMessage = {},
        onSendImage = { _, _ -> },
        onStartVoiceInput = {}
      )
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("christmas_snow_overlay").assertIsDisplayed()
    composeTestRule.onNodeWithTag("christmas_lights_garland").assertIsDisplayed()
    composeTestRule.onNodeWithTag("christmas_greeting_banner").assertIsDisplayed()
    composeTestRule.onNodeWithTag("v6_language_badge").assertTextContains("Urhobo", substring = true)
    composeTestRule.onNodeWithTag("christmas_chime_button").performClick()
    assertTrue(chimePlayed)
  }

  @Test
  fun `v6 screen renders new year countdown and fireworks overlay`() {
    var fireworksTriggered = false
    composeTestRule.setContent {
      CelestraV6UnifiedScreen(
        store = V6UnifiedStore(),
        isTyping = false,
        isListeningVoice = false,
        googleOrLocalName = "Jude",
        isCreatorMode = false,
        isDarkTheme = true,
        fireworksEnabled = true,
        activeFireworksSessionId = "ny-show-1",
        festiveEffectiveMode = com.example.ui.components.FestiveThemeMode.NEW_YEAR,
        festiveBannerDismissed = false,
        onTriggerNewYearFireworks = { fireworksTriggered = true },
        onSendMessage = {},
        onSendImage = { _, _ -> },
        onStartVoiceInput = {}
      )
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("new_year_banner").assertIsDisplayed()
    composeTestRule.onNodeWithTag("new_year_countdown_text").assertIsDisplayed()
    composeTestRule.onNodeWithTag("middle_chat_fireworks_overlay").assertIsDisplayed()
    composeTestRule.onNodeWithTag("new_year_fireworks_button").performClick()
    assertTrue(fireworksTriggered)
  }

  @Test
  fun `settings dialog exposes urhobo language override auto switch and festive controls`() {
    var selectedLang: String? = null
    var autoSwitchValue = true
    var selectedFestive = com.example.ui.components.FestiveThemeMode.AUTO_SEASONAL

    composeTestRule.setContent {
      CelestraSettingsDialog(
        themeLook = CelestraThemeLook.DARK,
        defaultAppEnabled = false,
        isDefaultAssistantActive = false,
        speakerEnabled = true,
        offlineModeEnabled = false,
        fireworksEnabled = true,
        voiceSettingsState = VoiceSettingsState(autoSwitchLanguage = true),
        onSelectThemeLook = {},
        onToggleDefaultApp = {},
        onLaunchSetDefaultAssistant = {},
        onToggleAutoSwitchLanguage = { autoSwitchValue = it },
        onSelectManualLanguageCode = { selectedLang = it },
        activeLanguageSummary = "CELESTRA AURA • Urhobo (Cloud Guided Phonetic Prosody + Text Fallback)",
        festiveThemeMode = selectedFestive,
        onSelectFestiveThemeMode = { selectedFestive = it },
        onToggleSpeaker = {},
        onToggleOfflineMode = {},
        onToggleFireworks = {},
        onClearChat = {},
        onOpenCybersecurity = {},
        onDismiss = {}
      )
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_auto_switch_language_switch").performScrollTo().assertIsDisplayed().performClick()
    assertEquals(false, autoSwitchValue)
    composeTestRule.onNodeWithTag("settings_lang_urh").performScrollTo().assertIsDisplayed().performClick()
    assertEquals("urh", selectedLang)
    composeTestRule.onNodeWithTag("settings_language_capability_status").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_festive_christmas").performScrollTo().assertIsDisplayed().performClick()
    assertEquals(com.example.ui.components.FestiveThemeMode.CHRISTMAS, selectedFestive)
    composeTestRule.onNodeWithTag("settings_preview_fireworks_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_pro_media_switch").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `v6 screen renders multimodal sync progress bar and CARD_SYNC_PROJECT card`() {
    var cancelled = false
    var openedWorld: com.example.util.V3WorldType? = null

    val syncContext = com.example.util.SharedMultimodalSessionContext(
      isWorkflowRunning = true,
      activeProjectTitle = "Lagos Cyber City App",
      taskSnapshots = listOf(
        com.example.util.SyncTaskSnapshot(
          taskId = "world_3d",
          label = "3D Environment",
          modality = com.example.util.SyncModality.WORLD_3D,
          priority = com.example.util.SyncTaskPriority.NORMAL_MEDIA,
          status = com.example.util.SyncTaskStatus.COMPLETED
        )
      )
    )

    val store = V6UnifiedStore(
      chats = listOf(
        V6BubbleMessage(
          who = "ai",
          text = "Your coordinated Lagos Cyber City project is synced.",
          cardKind = CelestraV6UnifiedHelper.CARD_SYNC_PROJECT,
          cardTitle = "⚡ Lagos Cyber City App • 3/3 Modules Synced",
          cardBody = "🌍 3D Scene: Cyber City • Night Neon",
          worldType = "city",
          syncTaskBadges = listOf("✅ Concept (12ms)", "✅ 3D Environment (5ms)", "✅ Software (4ms)"),
          syncCodeSnippet = "console.log('Lagos Cyber City App ready');"
        )
      )
    )

    composeTestRule.setContent {
      CelestraV6UnifiedScreen(
        store = store,
        isTyping = false,
        isListeningVoice = false,
        googleOrLocalName = "Jude",
        isCreatorMode = false,
        isDarkTheme = true,
        sharedMultimodalContext = syncContext,
        onCancelSyncWorkflow = { cancelled = true },
        onOpenSyncedWorld = { openedWorld = it },
        onSendMessage = {},
        onSendImage = { _, _ -> },
        onStartVoiceInput = {}
      )
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("v6_sync_progress_bar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("v6_sync_cancel_button").assertIsDisplayed().performClick()
    assertTrue(cancelled)

    composeTestRule.onNodeWithTag("v6_sync_project_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("v6_sync_open_world_button")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    assertEquals(com.example.util.V3WorldType.CITY, openedWorld)
  }

  @Test
  fun `settings dialog exposes multimodal sync switches and diagnostics card`() {
    var syncEnabled = true
    var parallelEnabled = true
    var diagnosticsChecked = false

    composeTestRule.setContent {
      CelestraSettingsDialog(
        themeLook = CelestraThemeLook.DARK,
        defaultAppEnabled = false,
        isDefaultAssistantActive = false,
        speakerEnabled = true,
        offlineModeEnabled = false,
        fireworksEnabled = true,
        multimodalSyncFlags = com.example.util.MultimodalSyncFlags(
          syncEngineEnabled = syncEnabled,
          parallelExecutionEnabled = parallelEnabled
        ),
        onToggleSyncEngine = { syncEnabled = it },
        onToggleParallelExecution = { parallelEnabled = it },
        onRunSyncDiagnostics = { diagnosticsChecked = true },
        onSelectThemeLook = {},
        onToggleDefaultApp = {},
        onLaunchSetDefaultAssistant = {},
        onToggleSpeaker = {},
        onToggleOfflineMode = {},
        onToggleFireworks = {},
        onClearChat = {},
        onOpenCybersecurity = {},
        onDismiss = {}
      )
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_sync_diagnostics_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_sync_engine_switch").performScrollTo().assertIsDisplayed().performClick()
    assertEquals(false, syncEnabled)
    composeTestRule.onNodeWithTag("settings_sync_parallel_switch").performScrollTo().assertIsDisplayed().performClick()
    assertEquals(false, parallelEnabled)
    composeTestRule.onNodeWithTag("settings_sync_verify_button").performScrollTo().assertIsDisplayed().performClick()
    assertTrue(diagnosticsChecked)
  }

  @Test
  fun `celestra unified voice v4 section displays single identity card banner and preview button`() {
    var previewCount = 0

    composeTestRule.setContent {
      CelestraSettingsDialog(
        themeLook = CelestraThemeLook.IPHONE_17,
        defaultAppEnabled = false,
        isDefaultAssistantActive = false,
        speakerEnabled = true,
        offlineModeEnabled = false,
        fireworksEnabled = true,
        voiceSettingsState = VoiceSettingsState(),
        voiceGuardStatus = "Unified Voice: CELESTRA (CELESTRA_UNIFIED_VOICE)",
        onSelectThemeLook = {},
        onToggleDefaultApp = {},
        onLaunchSetDefaultAssistant = {},
        onPreviewSignatureVoice = { previewCount++ },
        onToggleSpeaker = {},
        onToggleOfflineMode = {},
        onToggleFireworks = {},
        onClearChat = {},
        onOpenCybersecurity = {},
        onDismiss = {}
      )
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("3. CELESTRA UNIFIED VOICE (v4.0)").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_voice_studio_lock_banner").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_identity_unified_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText(CelestraVoiceProfile.CELESTRA_UNIFIED.personalityBlueprint.studioSummary).assertIsDisplayed()
    composeTestRule.onNodeWithTag("voice_preview_unified").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("settings_preview_signature_voice").performScrollTo().performClick()

    assertEquals(2, previewCount)
  }
}





