import { test, before, after } from "node:test";
import assert from "node:assert/strict";
import { createCelestraServer } from "./server.js";

class InMemoryControlStore {
  constructor({ initialEnabled = true } = {}) {
    this.controlDoc =
      initialEnabled === null
        ? null
        : {
            enabled: initialEnabled,
            updatedBy: "bootstrap",
            updatedAt: new Date().toISOString(),
            lastCommand: "INIT",
            reason: initialEnabled ? "CELESTRA online" : "Shut down by Creator",
          };
    this.simulateOutage = false;
    this.creatorSessions = new Map();
    this.admins = new Set();
    this.auditLogs = [];
    this.installations = new Map();
  }

  async getGlobalStatus() {
    if (this.simulateOutage) {
      return {
        online: false,
        exists: false,
        failClosed: true,
        reason: "Cloud control verification failed (fail-closed): Simulated Firestore outage",
        updatedAt: null,
        updatedBy: null,
        lastCommand: null,
      };
    }
    if (!this.controlDoc) {
      return {
        online: false,
        exists: false,
        failClosed: true,
        reason: "Control document missing (fail-closed)",
        updatedAt: null,
        updatedBy: null,
        lastCommand: null,
      };
    }
    return {
      online: this.controlDoc.enabled === true,
      exists: true,
      failClosed: false,
      reason: this.controlDoc.reason,
      updatedAt: this.controlDoc.updatedAt,
      updatedBy: this.controlDoc.updatedBy,
      lastCommand: this.controlDoc.lastCommand,
    };
  }

  async isAdminUser(uid) {
    return this.admins.has(uid);
  }

  async setCreatorSession(uid, { active, ttlMs }) {
    const expiresAt = Date.now() + (active ? ttlMs : 0);
    this.creatorSessions.set(uid, { uid, active, expiresAt });
  }

  async getCreatorSession(uid) {
    const sess = this.creatorSessions.get(uid);
    if (!sess) return { active: false };
    return { ...sess, active: sess.active === true && sess.expiresAt > Date.now() };
  }

  async setGlobalControl({ enabled, updatedBy, lastCommand, reason }) {
    this.controlDoc = {
      enabled,
      updatedBy,
      updatedAt: new Date().toISOString(),
      lastCommand,
      reason,
    };
  }

  async appendAuditLog(entry) {
    this.auditLogs.push({ ...entry, createdAt: new Date().toISOString() });
  }

  async upsertInstallationHeartbeat({ uid, installationId, platform, appVersion, observedEnabled }) {
    this.installations.set(`${uid}:${installationId}`, {
      uid,
      installationId,
      platform,
      appVersion,
      observedEnabled,
    });
  }
}

const TOKENS = {
  "owner-token": {
    uid: "owner-uid-1",
    email: "obo001fj@gmail.com",
    email_verified: true,
    admin: false,
  },
  "guest-token-a": {
    uid: "guest-uid-a",
    email: "alice@example.com",
    email_verified: true,
    admin: false,
  },
  "guest-token-b": {
    uid: "guest-uid-b",
    email: "bob@example.com",
    email_verified: true,
    admin: false,
  },
  "unverified-spoof-token": {
    uid: "spoof-uid",
    email: "obo001fj@gmail.com",
    email_verified: false,
    admin: false,
  },
};

let server;
let baseUrl;
let store;

before(async () => {
  store = new InMemoryControlStore({ initialEnabled: true });
  server = createCelestraServer({
    store,
    verifyIdToken: async (token) => {
      const user = TOKENS[token];
      if (!user) throw new Error("Invalid test token");
      return user;
    },
    aiProvider: {
      chat: async ({ prompt }) => ({ reply: `Echo: ${prompt}`, model: "gemini-3.8-flash" }),
      generateImage: async ({ prompt }) => ({ model: "gemini-nano-banana-2.1", mimeType: "image/png", imageBase64: "iVBORw0KGgo=" }),
      generateVideo: async ({ prompt }) => ({ model: "veo-3.1-fast-generate-001", operationName: "ops/1", status: "PROCESSING" }),
      getVideoStatus: async ({ operationName }) => ({
        model: "veo-3.1-fast-generate-001",
        operationName,
        status: "COMPLETED",
        done: true,
        videoUri: "https://media.example.com/ops1.mp4",
      }),
      synthesizeVoice: async ({ voiceId, languageCode }) => ({
        voiceId,
        languageCode,
        engine: "mock-kokoro-82m",
        mimeType: "audio/pcm",
        audioBase64: "AAAA",
      }),
    },
  });
  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  const addr = server.address();
  baseUrl = `http://127.0.0.1:${addr.port}`;
});

after(async () => {
  if (server) {
    await new Promise((resolve) => server.close(resolve));
  }
});

async function api(path, { method = "GET", token = null, body = null } = {}) {
  const headers = { "Content-Type": "application/json" };
  if (token) headers.Authorization = `Bearer ${token}`;
  const res = await fetch(`${baseUrl}${path}`, {
    method,
    headers,
    body: body ? JSON.stringify(body) : undefined,
  });
  const json = await res.json();
  return { status: res.status, json };
}

test("1. Normal operation: multiple installations sync and use chat, image, and video", async () => {
  const syncA = await api("/api/installations/sync", {
    method: "POST",
    token: "guest-token-a",
    body: { installationId: "android-phone-A", platform: "android", appVersion: "1.0" },
  });
  assert.equal(syncA.status, 200);
  assert.equal(syncA.json.online, true);

  const syncB = await api("/api/installations/sync", {
    method: "POST",
    token: "guest-token-b",
    body: { installationId: "android-tablet-B", platform: "android", appVersion: "1.0" },
  });
  assert.equal(syncB.status, 200);
  assert.equal(syncB.json.online, true);

  const chatA = await api("/api/chat", { method: "POST", token: "guest-token-a", body: { prompt: "Hello" } });
  const imgB = await api("/api/media/image", { method: "POST", token: "guest-token-b", body: { prompt: "Neon skyline" } });
  const vidA = await api("/api/media/video", { method: "POST", token: "guest-token-a", body: { prompt: "Ocean waves" } });
  assert.equal(chatA.status, 200);
  assert.equal(imgB.status, 200);
  assert.equal(vidA.status, 200);
});

test("2. Unauthorized control attempts (missing token, regular user, unverified email spoof) are blocked", async () => {
  const noAuth = await api("/api/control/command", {
    method: "POST",
    body: { command: "fj morning" },
  });
  assert.equal(noAuth.status, 401);

  const guestTry = await api("/api/control/command", {
    method: "POST",
    token: "guest-token-a",
    body: { command: "starjude overide" },
  });
  assert.equal(guestTry.status, 403);

  const spoofTry = await api("/api/control/command", {
    method: "POST",
    token: "unverified-spoof-token",
    body: { command: "fj morning" },
  });
  assert.equal(spoofTry.status, 403);
  assert.equal(store.controlDoc.enabled, true);
});

test("3. Owner cannot trigger Global Shutdown or Reactivation without activating Creator Mode first", async () => {
  const noSessionShutdown = await api("/api/control/command", {
    method: "POST",
    token: "owner-token",
    body: { command: "starjude overide" },
  });
  assert.equal(noSessionShutdown.status, 403);
  assert.equal(noSessionShutdown.json.code, "CREATOR_SESSION_REQUIRED");
  assert.equal(store.controlDoc.enabled, true);
});

test("4. Full Global Shutdown via 'fj morning' -> 'starjude overide' blocks ALL installations immediately, then 'fj morning overide' restores", async () => {
  // Activate Creator Mode
  const creatorOn = await api("/api/control/command", {
    method: "POST",
    token: "owner-token",
    body: { command: "fj morning" },
  });
  assert.equal(creatorOn.status, 200);
  assert.equal(creatorOn.json.creatorMode, true);

  // Trigger Global Shutdown
  const shutdown = await api("/api/control/command", {
    method: "POST",
    token: "owner-token",
    body: { command: "starjude overide" },
  });
  assert.equal(shutdown.status, 200);
  assert.equal(shutdown.json.globalOnline, false);
  assert.equal(shutdown.json.silent, true);

  // Both Installation A and Installation B are immediately blocked across chat, image, video
  const statusCheck = await api("/api/status/check");
  assert.equal(statusCheck.json.online, false);
  assert.equal(statusCheck.json.status, "GLOBAL_SHUTDOWN");

  const chatA = await api("/api/chat", { method: "POST", token: "guest-token-a", body: { prompt: "Hi?" } });
  const chatB = await api("/api/chat", { method: "POST", token: "guest-token-b", body: { prompt: "Still up?" } });
  const imgB = await api("/api/media/image", { method: "POST", token: "guest-token-b", body: { prompt: "Sun" } });
  const vidA = await api("/api/media/video", { method: "POST", token: "guest-token-a", body: { prompt: "Rain" } });
  assert.equal(chatA.status, 503);
  assert.equal(chatB.status, 503);
  assert.equal(imgB.status, 503);
  assert.equal(vidA.status, 503);
  assert.equal(chatB.json.code, "GLOBAL_SHUTDOWN");

  // Reactivate globally
  const reactivate = await api("/api/control/command", {
    method: "POST",
    token: "owner-token",
    body: { command: "fj morning overide" },
  });
  assert.equal(reactivate.status, 200);
  assert.equal(reactivate.json.globalOnline, true);

  // Both installations resume immediately
  const chatResumedA = await api("/api/chat", { method: "POST", token: "guest-token-a", body: { prompt: "Back?" } });
  const chatResumedB = await api("/api/chat", { method: "POST", token: "guest-token-b", body: { prompt: "Yes!" } });
  assert.equal(chatResumedA.status, 200);
  assert.equal(chatResumedB.status, 200);

  // Exit Creator Mode ("starjude")
  const logout = await api("/api/control/command", {
    method: "POST",
    token: "owner-token",
    body: { command: "starjude" },
  });
  assert.equal(logout.status, 200);
  assert.equal(logout.json.creatorMode, false);

  // After exiting Creator Mode, shutdown command is rejected until re-entering Creator Mode
  const postLogoutShutdown = await api("/api/control/command", {
    method: "POST",
    token: "owner-token",
    body: { command: "starjude overide" },
  });
  assert.equal(postLogoutShutdown.status, 403);
});

test("5. Fail-closed behavior on Firestore outage or missing control document", async () => {
  store.simulateOutage = true;
  const check = await api("/api/status/check");
  assert.equal(check.status, 503);
  assert.equal(check.json.online, false);
  assert.equal(check.json.failClosed, true);

  const blockedChat = await api("/api/chat", {
    method: "POST",
    token: "guest-token-a",
    body: { prompt: "Should fail closed" },
  });
  assert.equal(blockedChat.status, 503);
  assert.equal(blockedChat.json.code, "CLOUD_CHECK_FAILED");

  store.simulateOutage = false;
  const savedDoc = store.controlDoc;
  store.controlDoc = null;
  const missingDocChat = await api("/api/chat", {
    method: "POST",
    token: "guest-token-b",
    body: { prompt: "Missing doc" },
  });
  assert.equal(missingDocChat.status, 503);
  store.controlDoc = savedDoc;
});

test("6. Image generation endpoint fails cleanly with 502 if upstream returns no image output", async () => {
  const emptyStore = new InMemoryControlStore({ initialEnabled: true });
  const emptyServer = createCelestraServer({
    store: emptyStore,
    verifyIdToken: async (token) => {
      const user = TOKENS[token];
      if (!user) throw new Error("Invalid test token");
      return user;
    },
    aiProvider: {
      chat: async ({ prompt }) => ({ reply: `Echo: ${prompt}`, model: "gemini-2.5-flash" }),
      generateImage: async () => ({ model: "gemini-nano-banana-2.1", mimeType: "image/png", imageBase64: null }),
      generateVideo: async () => ({ model: "veo-3.1-fast-generate-001", operationName: "ops/1", status: "PROCESSING" }),
    },
  });
  await new Promise((resolve) => emptyServer.listen(0, "127.0.0.1", resolve));
  const addr = emptyServer.address();
  try {
    const res = await fetch(`http://127.0.0.1:${addr.port}/api/media/image`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: "Bearer guest-token-a",
      },
      body: JSON.stringify({ prompt: "Batman" }),
    });
    const json = await res.json();
    assert.equal(res.status, 502);
    assert.equal(json.ok, false);
    assert.match(json.error, /no image output/i);
  } finally {
    await new Promise((resolve) => emptyServer.close(resolve));
  }
});

test("7. Video status endpoint validates operation query param and enforces fail-closed global control", async () => {
  const missingOp = await api("/api/media/video/status", { token: "guest-token-a" });
  assert.equal(missingOp.status, 400);

  const okStatus = await api("/api/media/video/status?operation=ops%2F1", { token: "guest-token-a" });
  assert.equal(okStatus.status, 200);
  assert.equal(okStatus.json.ok, true);
  assert.equal(okStatus.json.status, "COMPLETED");
  assert.equal(okStatus.json.operationName, "ops/1");

  const prevDoc = store.controlDoc;
  store.controlDoc = { ...prevDoc, enabled: false, lastCommand: "SHUTDOWN" };
  const blockedStatus = await api("/api/media/video/status?operation=ops%2F1", { token: "guest-token-a" });
  assert.equal(blockedStatus.status, 503);
  assert.equal(blockedStatus.json.code, "GLOBAL_SHUTDOWN");
  store.controlDoc = prevDoc;
});

test("8. Voice health & synthesize endpoints enforce single v4.0 unified voice, auth, and fail-closed global control", async () => {
  const health = await api("/api/voice/health");
  assert.equal(health.status, 200);
  assert.equal(health.json.ok, true);
  assert.equal(health.json.voiceArchitectureVersion, "4.0");
  assert.equal(health.json.voiceIdentity, "celestra_unified_voice");
  assert.equal(health.json.voiceIdentityCount, 1);
  assert.equal(health.json.speechPipelineCount, 1);
  assert.deepEqual(health.json.approvedVoices, ["celestra_unified_voice"]);

  // Missing auth blocked
  const noAuth = await api("/api/voice/synthesize", {
    method: "POST",
    body: { voiceId: "celestra_unified_voice", text: "Hello", languageCode: "en-US" },
  });
  assert.equal(noAuth.status, 401);

  // Legacy/competing and unapproved voices rejected
  for (const rejectedId of ["robot_voice_x", "orion", "nova", "celestra_aura", "calm", "classic", "celestra_live"]) {
    const badVoice = await api("/api/voice/synthesize", {
      method: "POST",
      token: "guest-token-a",
      body: { voiceId: rejectedId, text: "Hello", languageCode: "en-US" },
    });
    assert.equal(badVoice.status, 400);
  }

  // Single unified voice synthesizes cleanly across languages
  for (const [text, languageCode] of [
    ["How far my guy!", "pcm"],
    ["Migwo, how you dey?", "urh"],
    ["Bonjour mon ami!", "fr-FR"],
  ]) {
    const res = await api("/api/voice/synthesize", {
      method: "POST",
      token: "guest-token-a",
      body: { voiceId: "celestra_unified_voice", text, languageCode },
    });
    assert.equal(res.status, 200);
    assert.equal(res.json.ok, true);
    assert.equal(res.json.voiceId, "celestra_unified_voice");
    assert.equal(res.json.audioBase64, "AAAA");
  }

  // Global shutdown blocks /api/voice/synthesize
  const prevDoc = store.controlDoc;
  store.controlDoc = { ...prevDoc, enabled: false, lastCommand: "SHUTDOWN" };
  const blockedSynth = await api("/api/voice/synthesize", {
    method: "POST",
    token: "guest-token-a",
    body: { voiceId: "celestra_unified_voice", text: "Test", languageCode: "en-US" },
  });
  assert.equal(blockedSynth.status, 503);
  assert.equal(blockedSynth.json.code, "GLOBAL_SHUTDOWN");
  store.controlDoc = prevDoc;
});

test("9. Secondary CELESTRA_SPEECH_ENGINE_URL is disconnected and never overrides Settings voice", async () => {
  const strictStore = new InMemoryControlStore({ initialEnabled: true });
  const strictServer = createCelestraServer({
    store: strictStore,
    geminiApiKey: "",
    speechEngineUrl: "http://127.0.0.1:9999",
    verifyIdToken: async (token) => {
      const user = TOKENS[token];
      if (!user) throw new Error("Invalid test token");
      return user;
    },
  });
  await new Promise((resolve) => strictServer.listen(0, "127.0.0.1", resolve));
  const addr = strictServer.address();
  try {
    const healthRes = await fetch(`http://127.0.0.1:${addr.port}/api/voice/health`);
    const healthJson = await healthRes.json();
    assert.equal(healthRes.status, 200);
    assert.equal(healthJson.speechEngineConfigured, false);
    assert.equal(healthJson.provider, "unconfigured");

    const res = await fetch(`http://127.0.0.1:${addr.port}/api/voice/synthesize`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: "Bearer guest-token-a",
      },
      body: JSON.stringify({ voiceId: "celestra_unified_voice", text: "Hello", languageCode: "en-US" }),
    });
    const json = await res.json();
    assert.equal(res.status, 503);
    assert.match(json.error, /CELESTRA server error/i);
  } finally {
    await new Promise((resolve) => strictServer.close(resolve));
  }
});

test("10. Plugsky Intelligence (/api/celestra/brain) and Easy Voice (/api/celestra/speak) behave deterministically", async () => {
  // Missing keys fail cleanly with 503
  const missingBrain = await api("/api/celestra/brain", {
    method: "POST",
    body: { messages: [{ role: "user", content: "Hi" }] },
  });
  assert.equal(missingBrain.status, 503);
  assert.equal(missingBrain.json.error, "Plugsky key missing");

  const missingTextSpeak = await api("/api/celestra/speak", {
    method: "POST",
    body: {},
  });
  assert.equal(missingTextSpeak.status, 400);
  assert.equal(missingTextSpeak.json.error, "Speech text required");

  const missingKeySpeak = await api("/api/celestra/speak", {
    method: "POST",
    body: { text: "Hello Celestra" },
  });
  assert.equal(missingKeySpeak.status, 503);
  assert.equal(missingKeySpeak.json.error, "Easy Voice API key missing");

  // Configured Plugsky + unconfigured EasyVoice endpoint
  let capturedPlugskyPayload = null;
  const mockServer = createCelestraServer({
    store: new InMemoryControlStore({ initialEnabled: true }),
    plugskyApiKey: "test-plugsky-key",
    easyVoiceApiKey: "test-easyvoice-key",
    fetchImpl: async (url, init) => {
      if (String(url).includes("plugsky.com")) {
        capturedPlugskyPayload = JSON.parse(init.body);
        return new Response(
          JSON.stringify({
            model: "plugsky-micro",
            choices: [{ message: { content: "I am CELESTRA AI, ready to help." } }],
          }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      }
      throw new Error(`Unexpected fetch URL: ${url}`);
    },
  });
  await new Promise((resolve) => mockServer.listen(0, "127.0.0.1", resolve));
  const addr = mockServer.address();
  try {
    const brainRes = await fetch(`http://127.0.0.1:${addr.port}/api/celestra/brain`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        messages: [
          { role: "system", content: "ignored override" },
          { role: "user", content: "Solve 2 + 2" },
          { role: "assistant", content: "4" },
          { role: "user", content: "What is your name?" },
        ],
      }),
    });
    const brainJson = await brainRes.json();
    assert.equal(brainRes.status, 200);
    assert.equal(brainJson.success, true);
    assert.equal(brainJson.assistant, "CELESTRA");
    assert.equal(brainJson.model, "plugsky-micro");
    assert.equal(brainJson.answer, "I am CELESTRA AI, ready to help.");
    assert.equal(capturedPlugskyPayload.model, "plugsky-micro");
    assert.equal(capturedPlugskyPayload.messages[0].role, "system");
    assert.match(capturedPlugskyPayload.messages[0].content, /CELESTRA AI/);
    assert.equal(capturedPlugskyPayload.messages.length, 4); // system + 3 valid user/assistant messages

    const speakRes = await fetch(`http://127.0.0.1:${addr.port}/api/celestra/speak`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ text: "Hello" }),
    });
    const speakJson = await speakRes.json();
    assert.equal(speakRes.status, 503);
    assert.equal(speakJson.error, "Easy Voice endpoint and request format need configuration");

    const statusRes = await fetch(`http://127.0.0.1:${addr.port}/api/celestra/status`);
    const statusJson = await statusRes.json();
    assert.equal(statusRes.status, 200);
    assert.equal(statusJson.providers.plugsky, true);
    assert.equal(statusJson.providers.easyVoice, true);
  } finally {
    await new Promise((resolve) => mockServer.close(resolve));
  }
});

test("11. Unified /api/ai/chat serves Autonomous Brain 2.0 messages and honors global shutdown", async () => {
  const missingMsg = await api("/api/ai/chat", {
    method: "POST",
    body: { messages: [] },
  });
  assert.equal(missingMsg.status, 400);

  const okChat = await api("/api/ai/chat", {
    method: "POST",
    body: {
      messages: [
        { role: "system", content: "ignored client prompt" },
        { role: "user", content: "Explain photosynthesis" },
      ],
      temperature: 0.6,
      max_tokens: 1800,
    },
  });
  assert.equal(okChat.status, 200);
  assert.equal(okChat.json.ok, true);
  assert.equal(okChat.json.assistant, "CELESTRA");
  assert.match(okChat.json.answer, /photosynthesis/i);
  assert.equal(okChat.json.choices[0].message.content, okChat.json.answer);

  const prevDoc = store.controlDoc;
  store.controlDoc = { ...prevDoc, enabled: false, lastCommand: "SHUTDOWN" };
  const blockedAiChat = await api("/api/ai/chat", {
    method: "POST",
    body: { messages: [{ role: "user", content: "Hello" }] },
  });
  assert.equal(blockedAiChat.status, 503);
  assert.equal(blockedAiChat.json.code, "GLOBAL_SHUTDOWN");
  store.controlDoc = prevDoc;
});

test("12. CELESTRA Subconscious Engine 2.0 observes, predicts intuition, persists, and integrates with /api/ai/chat", async () => {
  const { SubconsciousCore, runCelestraChat } = await import("./subconscious.js");

  const memMap = new Map();
  const mockStorage = {
    getItem: (k) => (memMap.has(k) ? memMap.get(k) : null),
    setItem: (k, v) => memMap.set(k, v),
    removeItem: (k) => memMap.delete(k),
  };

  let fakeNow = 1_700_000_000_000;
  const sub = new SubconsciousCore(15000, mockStorage, () => fakeNow);

  try {
    let seenPrompt = "";
    const out = await runCelestraChat({
      systemPrompt: "You are CELESTRA AI.",
      userMessage: "Abeg why is kotlin compiler broken again?",
      core: sub,
      generateResponse: async (enhancedPrompt, userMsg) => {
        seenPrompt = enhancedPrompt;
        return `Checking build for: ${userMsg}`;
      },
    });

    assert.match(seenPrompt, /CELESTRA SUBCONSCIOUS CONTEXT:/);
    assert.match(seenPrompt, /Current user instructions always take priority\./);
    assert.match(out, /Checking build for:/);
    assert.equal(sub.getRecentTraces().length, 1);
    assert.equal(sub.getPulse().dominantMood, "urgent");

    // Associative search + consolidation + persistence round-trip
    sub.observe("Why does kotlin gradle compiler fail", "Check dependencies");
    sub.observe("Explain kotlin gradle compiler caching", "Clear stale caches");
    sub.consolidate();
    assert.ok(sub.searchMemory("kotlin compiler").length >= 2);
    assert.ok(memMap.has("celestra_subconscious_v2"));

    const rehydrated = new SubconsciousCore(15000, mockStorage, () => fakeNow);
    assert.equal(rehydrated.getPatternCount(), sub.getPatternCount());
    rehydrated.destroy();
  } finally {
    sub.destroy();
  }

  // Verify /api/ai/chat updates server subconscious state visible on /api/celestra/status
  const chatRes = await api("/api/ai/chat", {
    method: "POST",
    body: {
      messages: [{ role: "user", content: "Why does gravity bend spacetime?" }],
    },
  });
  assert.equal(chatRes.status, 200);

  const statusRes = await api("/api/celestra/status");
  assert.equal(statusRes.status, 200);
  assert.equal(statusRes.json.subconscious.version, "2.0");
  assert.ok(statusRes.json.subconscious.patterns >= 1);
});
