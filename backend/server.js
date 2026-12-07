import http from "node:http";
import { verifyFirebaseIdToken, isVerifiedCelestraOwner } from "./auth.js";
import { FirestoreRestControlStore } from "./firestoreControl.js";
import { SlidingWindowRateLimiter } from "./rateLimiter.js";
import {
  SubconsciousCore,
  getCelestraIntuition,
  observeCelestraInteraction,
} from "./subconscious.js";

// Exact 4 CELESTRA owner commands preserved from CelestraSecurityManager
const CODE_CREATOR_ON = "fj morning";
const CODE_LOGOUT = "starjude";
const CODE_GLOBAL_SHUTDOWN = "starjude overide";
const CODE_GLOBAL_REACTIVATE = "fj morning overide";

const MAX_BODY_BYTES = 1_048_576; // 1MB

const UNIFIED_VOICE_ID = "celestra_unified_voice";
const UNIFIED_GEMINI_VOICE = "Sulafat";
const APPROVED_VOICE_IDS = Object.freeze([UNIFIED_VOICE_ID]);

const CELESTRA_BRAIN_PERSONALITY = `
You are CELESTRA AI.
You are one unified assistant with your own identity.
You are intelligent, conversational, warm and confident.
Understand questions, solve mathematics, write code,
explain concepts and reason carefully.
Preserve conversation context and be honest about uncertainty.
`;

async function celestraEasyVoice(text, { apiKey, endpoint, fetchImpl = fetch } = {}) {
  if (!apiKey) {
    throw new Error("Easy Voice API key missing");
  }
  if (!endpoint) {
    throw new Error("Easy Voice endpoint and request format need configuration");
  }
  const response = await fetchImpl(endpoint, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${apiKey}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ text, format: "mp3" }),
  });
  if (!response.ok) {
    const errText = await response.text().catch(() => "");
    throw new Error(errText || `Easy Voice failed (${response.status})`);
  }
  return Buffer.from(await response.arrayBuffer());
}

function isAllowedSpeechServerUrl(rawUrl) {
  if (!rawUrl || typeof rawUrl !== "string") return false;
  try {
    const parsed = new URL(rawUrl.trim());
    return parsed.protocol === "https:" || parsed.protocol === "http:";
  } catch {
    return false;
  }
}

function normalizeCommand(raw) {
  return String(raw || "")
    .trim()
    .toLowerCase()
    .replace(/\s+/g, " ")
    .trim();
}

function sendJson(res, statusCode, payload, extraHeaders = {}) {
  const body = JSON.stringify(payload);
  res.writeHead(statusCode, {
    "Content-Type": "application/json; charset=utf-8",
    "Content-Length": Buffer.byteLength(body),
    "X-Content-Type-Options": "nosniff",
    "Cache-Control": "no-store",
    ...extraHeaders,
  });
  res.end(body);
}

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    let total = 0;
    const chunks = [];
    req.on("data", (chunk) => {
      total += chunk.length;
      if (total > MAX_BODY_BYTES) {
        reject(Object.assign(new Error("Payload too large"), { statusCode: 413 }));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => {
      const raw = Buffer.concat(chunks).toString("utf8").trim();
      if (!raw) {
        resolve({});
        return;
      }
      try {
        resolve(JSON.parse(raw));
      } catch {
        reject(Object.assign(new Error("Invalid JSON body"), { statusCode: 400 }));
      }
    });
    req.on("error", reject);
  });
}

function createDefaultAiProvider(config) {
  return {
    async chat({ prompt }) {
      const apiKey = config.geminiApiKey;
      if (!apiKey) {
        throw Object.assign(
          new Error("Server GEMINI_API_KEY not configured"),
          { statusCode: 503 }
        );
      }
      const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(
        config.chatModel
      )}:generateContent`;
      const res = await fetch(url, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "x-goog-api-key": apiKey,
        },
        body: JSON.stringify({
          contents: [{ role: "user", parts: [{ text: prompt }] }],
        }),
      });
      if (!res.ok) {
        throw new Error(`Gemini upstream error: HTTP ${res.status}`);
      }
      const data = await res.json();
      const text =
        data?.candidates?.[0]?.content?.parts
          ?.map((p) => p.text || "")
          .join("")
          .trim() || "";
      return { reply: text, model: config.chatModel };
    },

    async generateImage({ prompt, imageBase64 = null, imageMimeType = "image/png" }) {
      const apiKey = config.geminiApiKey;
      if (!apiKey) {
        throw Object.assign(
          new Error("Server GEMINI_API_KEY not configured"),
          { statusCode: 503 }
        );
      }
      const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(
        config.imageModel
      )}:generateContent`;
      const requestParts = [];
      if (typeof imageBase64 === "string" && imageBase64.trim()) {
        requestParts.push({
          inlineData: {
            mimeType: String(imageMimeType || "image/png"),
            data: imageBase64.trim(),
          },
        });
      }
      requestParts.push({ text: prompt });

      const res = await fetch(url, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "x-goog-api-key": apiKey,
        },
        body: JSON.stringify({
          contents: [{ role: "user", parts: requestParts }],
          generationConfig: { responseModalities: ["IMAGE"] },
        }),
      });
      if (!res.ok) {
        throw Object.assign(
          new Error(`Gemini image upstream error: HTTP ${res.status}`),
          { statusCode: 502 }
        );
      }
      const data = await res.json();
      const parts = data?.candidates?.[0]?.content?.parts || [];
      const imgPart = parts.find(
        (p) =>
          p.inlineData?.data &&
          (!p.inlineData.mimeType || String(p.inlineData.mimeType).startsWith("image/"))
      );
      if (!imgPart?.inlineData?.data) {
        throw Object.assign(
          new Error("Image generation provider returned no image output"),
          { statusCode: 502 }
        );
      }
      return {
        model: config.imageModel,
        mimeType: imgPart.inlineData.mimeType || "image/png",
        imageBase64: imgPart.inlineData.data,
      };
    },

    async generateVideo({ prompt }) {
      const apiKey = config.geminiApiKey;
      if (!apiKey) {
        throw Object.assign(
          new Error("Server GEMINI_API_KEY / Vertex config not configured"),
          { statusCode: 503 }
        );
      }
      const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(
        config.videoModel
      )}:predictLongRunning`;
      const res = await fetch(url, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "x-goog-api-key": apiKey,
        },
        body: JSON.stringify({
          instances: [{ prompt }],
        }),
      });
      if (!res.ok) {
        throw new Error(`Veo upstream error: HTTP ${res.status}`);
      }
      const op = await res.json();
      return {
        model: config.videoModel,
        operationName: op?.name || null,
        status: op?.done ? "COMPLETED" : "PROCESSING",
      };
    },

    async getVideoStatus({ operationName }) {
      const apiKey = config.geminiApiKey;
      if (!apiKey) {
        throw Object.assign(
          new Error("Server GEMINI_API_KEY / Vertex config not configured"),
          { statusCode: 503 }
        );
      }
      const cleanOp = String(operationName || "").replace(/^\/+/, "");
      const url = `https://generativelanguage.googleapis.com/v1beta/${cleanOp}`;
      const res = await fetch(url, {
        method: "GET",
        headers: {
          "Content-Type": "application/json",
          "x-goog-api-key": apiKey,
        },
      });
      if (!res.ok) {
        throw Object.assign(
          new Error(`Veo status upstream error: HTTP ${res.status}`),
          { statusCode: 502 }
        );
      }
      const op = await res.json();
      const videoUri =
        op?.response?.generateVideoResponse?.generatedSamples?.[0]?.video?.uri ||
        op?.response?.generatedVideos?.[0]?.video?.uri ||
        null;
      return {
        model: config.videoModel,
        operationName: op?.name || cleanOp,
        status: op?.done ? "COMPLETED" : "PROCESSING",
        done: op?.done === true,
        videoUri,
      };
    },

    async synthesizeVoice({
      voiceId,
      text,
      languageCode,
      emotion,
      speed,
      expressiveness,
      laughterStyle,
      isStandaloneLaughter,
    }) {
      if (voiceId !== UNIFIED_VOICE_ID) {
        throw Object.assign(
          new Error(`Unauthorized voiceId '${voiceId}'. Only single unified identity '${UNIFIED_VOICE_ID}' is supported in CELESTRA v4.0.`),
          { statusCode: 400 }
        );
      }

      // Single Settings Voice Only: secondary TTS provider routing is disconnected.
      if (!config.geminiApiKey) {
        throw Object.assign(
          new Error("Selected CELESTRA voice engine not configured (GEMINI_API_KEY missing)"),
          { statusCode: 503 }
        );
      }

      const geminiVoiceName = UNIFIED_GEMINI_VOICE;
      const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(
        config.ttsModel
      )}:generateContent`;
      const speechConfig = languageCode
        ? { voiceConfig: { prebuiltVoiceConfig: { voiceName: geminiVoiceName } }, languageCode }
        : { voiceConfig: { prebuiltVoiceConfig: { voiceName: geminiVoiceName } } };

      const promptText = isStandaloneLaughter
        ? `Perform ONLY a brief authentic non-verbal human ${laughterStyle || "soft chuckle"} in the exact ${voiceId} persona without speaking words or saying 'ha ha'.`
        : `Speak naturally in ${languageCode || "en-US"} with ${emotion || "warm"} tone at speed ${speed}: ${text}`;

      const res = await fetch(url, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "x-goog-api-key": config.geminiApiKey,
        },
        body: JSON.stringify({
          contents: [{ role: "user", parts: [{ text: promptText }] }],
          generationConfig: {
            responseModalities: ["AUDIO"],
            speechConfig,
          },
        }),
      });
      if (res.status === 429) {
        throw Object.assign(new Error("Gemini TTS rate limit (429)"), { statusCode: 429 });
      }
      if (!res.ok) {
        throw Object.assign(new Error(`Gemini TTS upstream error: HTTP ${res.status}`), { statusCode: 502 });
      }
      const data = await res.json();
      const parts = data?.candidates?.[0]?.content?.parts || [];
      const audioPart = parts.find(
        (p) => p.inlineData?.data && String(p.inlineData?.mimeType || "").startsWith("audio/")
      );
      if (!audioPart?.inlineData?.data) {
        throw Object.assign(new Error("Gemini TTS returned no audio payload"), { statusCode: 502 });
      }
      return {
        voiceId,
        languageCode,
        engine: config.ttsModel,
        mimeType: audioPart.inlineData.mimeType || "audio/pcm",
        audioBase64: audioPart.inlineData.data,
      };
    },
  };
}

export function createCelestraServer(options = {}) {
  const config = {
    projectId: options.projectId || process.env.FIREBASE_PROJECT_ID || "gen-lang-client-0125479303",
    databaseId:
      options.databaseId ||
      process.env.FIRESTORE_DATABASE_ID ||
      "ai-studio-android-celestra-0791c9e3-fbf9-4e1c-9d31-67a449f4d7d9",
    ownerEmail: options.ownerEmail || process.env.CELESTRA_OWNER_EMAIL || "obo001fj@gmail.com",
    geminiApiKey: options.geminiApiKey ?? process.env.GEMINI_API_KEY ?? "",
    chatModel: options.chatModel || process.env.GEMINI_CHAT_MODEL || "gemini-3.8-flash",
    imageModel: options.imageModel || process.env.GEMINI_IMAGE_MODEL || "gemini-nano-banana-2.1",
    ttsModel: options.ttsModel || process.env.GEMINI_TTS_MODEL || "gemini-3.1-flash-tts-preview",
    videoModel: options.videoModel || process.env.VEO_VIDEO_MODEL || "veo-3.1-fast-generate-001",
    speechEngineUrl: options.speechEngineUrl ?? process.env.CELESTRA_SPEECH_ENGINE_URL ?? "",
    speechEngineApiKey: options.speechEngineApiKey ?? process.env.CELESTRA_SPEECH_ENGINE_API_KEY ?? "",
    plugskyApiKey: options.plugskyApiKey ?? process.env.PLUGSKY_API_KEY ?? "",
    easyVoiceApiKey: options.easyVoiceApiKey ?? process.env.EASYVOICE_API_KEY ?? "",
    easyVoiceEndpoint: options.easyVoiceEndpoint ?? process.env.EASYVOICE_ENDPOINT ?? "",
    fetchImpl: options.fetchImpl || fetch,
    allowedOrigins: (
      options.allowedOrigins ||
      process.env.CELESTRA_ALLOWED_ORIGINS ||
      "http://localhost:3000,https://celestra.app"
    )
      .split(",")
      .map((s) => s.trim())
      .filter(Boolean),
    creatorSessionTtlMs: options.creatorSessionTtlMs || 15 * 60 * 1000,
  };

  const store =
    options.store ||
    new FirestoreRestControlStore({
      projectId: config.projectId,
      databaseId: config.databaseId,
      serviceAccountJson: process.env.FIREBASE_SERVICE_ACCOUNT_JSON,
      credentialsPath: process.env.GOOGLE_APPLICATION_CREDENTIALS,
    });

  const tokenVerifier =
    options.verifyIdToken || ((token) => verifyFirebaseIdToken(token, config.projectId));

  const aiProvider = options.aiProvider || createDefaultAiProvider(config);
  const subconscious =
    options.subconscious ||
    new SubconsciousCore(options.subconsciousConsolidateMs ?? 15000);
  const controlLimiter = new SlidingWindowRateLimiter({
    maxRequests: options.controlMaxRequestsPerMin || 25,
    windowMs: 60_000,
  });
  const aiLimiter = new SlidingWindowRateLimiter({
    maxRequests: options.aiMaxRequestsPerMin || 60,
    windowMs: 60_000,
  });

  function buildCorsHeaders(req) {
    const origin = req.headers.origin;
    if (!origin || !config.allowedOrigins.includes(origin)) {
      return {};
    }
    return {
      "Access-Control-Allow-Origin": origin,
      Vary: "Origin",
      "Access-Control-Allow-Headers": "Authorization, Content-Type, X-Firebase-AppCheck, X-Installation-Id",
      "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
    };
  }

  async function authenticateRequest(req) {
    const authHeader = req.headers.authorization || "";
    if (!authHeader.startsWith("Bearer ")) {
      return { ok: false, status: 401, error: "Missing Bearer Firebase ID token" };
    }
    const token = authHeader.slice(7).trim();
    try {
      const user = await tokenVerifier(token);
      return { ok: true, user };
    } catch (err) {
      return { ok: false, status: 401, error: `Invalid auth token: ${err.message}` };
    }
  }

  async function requireCelestraOnline(req, res, corsHeaders) {
    const status = await store.getGlobalStatus();
    if (!status.online) {
      sendJson(
        res,
        503,
        {
          online: false,
          code: status.failClosed ? "CLOUD_CHECK_FAILED" : "GLOBAL_SHUTDOWN",
          error: status.failClosed
            ? "CELESTRA unavailable: cloud control check failed (fail-closed)."
            : "CELESTRA is shut down by creator Fejiro. All engines offline. Waiting for creator to reactivate.",
          reason: status.reason,
        },
        corsHeaders
      );
      return null;
    }
    return status;
  }

  const server = http.createServer(async (req, res) => {
    const corsHeaders = buildCorsHeaders(req);
    const urlPath = (req.url || "/").split("?")[0];
    const clientIp = (req.headers["x-forwarded-for"] || req.socket.remoteAddress || "unknown")
      .toString()
      .split(",")[0]
      .trim();

    if (req.method === "OPTIONS") {
      res.writeHead(204, corsHeaders);
      res.end();
      return;
    }

    try {
      if (req.method === "GET" && urlPath === "/health") {
        sendJson(res, 200, { ok: true, service: "celestra-global-control-2.0" }, corsHeaders);
        return;
      }

      if (req.method === "GET" && urlPath === "/api/status/check") {
        const status = await store.getGlobalStatus();
        const httpCode = status.failClosed ? 503 : 200;
        sendJson(
          res,
          httpCode,
          {
            online: status.online,
            status: status.online ? "ONLINE" : status.failClosed ? "FAIL_CLOSED" : "GLOBAL_SHUTDOWN",
            failClosed: status.failClosed,
            reason: status.reason,
            updatedAt: status.updatedAt,
            updatedBy: status.updatedBy,
            lastCommand: status.lastCommand,
          },
          corsHeaders
        );
        return;
      }

      if (req.method === "POST" && urlPath === "/api/installations/sync") {
        const authRes = await authenticateRequest(req);
        if (!authRes.ok) {
          sendJson(res, authRes.status, { error: authRes.error }, corsHeaders);
          return;
        }
        const body = await readJsonBody(req);
        const installationId = String(body.installationId || req.headers["x-installation-id"] || "").trim();
        if (!installationId || !/^[a-zA-Z0-9_.-]{3,128}$/.test(installationId)) {
          sendJson(res, 400, { error: "Valid installationId required" }, corsHeaders);
          return;
        }
        const status = await store.getGlobalStatus();
        await store.upsertInstallationHeartbeat({
          uid: authRes.user.uid,
          installationId,
          platform: body.platform || "android",
          appVersion: body.appVersion || "1.0",
          observedEnabled: status.online,
        });
        sendJson(
          res,
          status.failClosed ? 503 : 200,
          {
            ok: !status.failClosed,
            installationId,
            online: status.online,
            status: status.online ? "ONLINE" : status.failClosed ? "FAIL_CLOSED" : "GLOBAL_SHUTDOWN",
            reason: status.reason,
          },
          corsHeaders
        );
        return;
      }

      if (req.method === "POST" && urlPath === "/api/control/command") {
        const rate = controlLimiter.checkAndRecord(`ctrl:${clientIp}`);
        if (!rate.allowed) {
          sendJson(res, 429, { error: "Too many control requests. Slow down." }, corsHeaders);
          return;
        }

        const authRes = await authenticateRequest(req);
        if (!authRes.ok) {
          sendJson(res, authRes.status, { error: authRes.error }, corsHeaders);
          return;
        }
        const user = authRes.user;
        const isOwner = await isVerifiedCelestraOwner(user, store, config.ownerEmail);
        if (!isOwner) {
          await store
            .appendAuditLog({
              action: "UNAUTHORIZED_CONTROL_ATTEMPT",
              uid: user.uid,
              email: user.email || "",
              status: "DENIED",
              detail: "Non-owner attempted global control command",
            })
            .catch(() => {});
          sendJson(res, 403, { error: "Access denied" }, corsHeaders);
          return;
        }

        const body = await readJsonBody(req);
        const normalized = normalizeCommand(body.command);
        if (!normalized || normalized.length > 100) {
          sendJson(res, 400, { error: "Command required" }, corsHeaders);
          return;
        }

        if (normalized === CODE_CREATOR_ON) {
          await store.setCreatorSession(user.uid, {
            active: true,
            ttlMs: config.creatorSessionTtlMs,
          });
          const status = await store.getGlobalStatus();
          await store.appendAuditLog({
            action: "CREATOR_MODE_ON",
            uid: user.uid,
            email: user.email || "",
            status: "SUCCESS",
            detail: "Creator session activated (15m TTL)",
          });
          sendJson(
            res,
            200,
            {
              ok: true,
              creatorMode: true,
              globalOnline: status.online,
              message: status.online
                ? "Welcome back Fejiro, Yes Boss, I am back, Sir Fejiro. Thank you, Boss."
                : "Welcome back Fejiro, Yes Boss, I am back, Sir Fejiro. Thank you, Boss. Global engines remain offline until global reactivation.",
            },
            corsHeaders
          );
          return;
        }

        if (normalized === CODE_LOGOUT) {
          const session = await store.getCreatorSession(user.uid);
          if (!session.active) {
            sendJson(res, 403, { error: "Access denied", code: "CREATOR_SESSION_REQUIRED" }, corsHeaders);
            return;
          }
          await store.setCreatorSession(user.uid, { active: false, ttlMs: 0 });
          const status = await store.getGlobalStatus();
          await store.appendAuditLog({
            action: "CREATOR_MODE_OFF",
            uid: user.uid,
            email: user.email || "",
            status: "SUCCESS",
            detail: "Creator exited to Guest Mode",
          });
          sendJson(
            res,
            200,
            {
              ok: true,
              creatorMode: false,
              globalOnline: status.online,
              message: "Yes Boss, deactivated. Back to guest mode, Sir Fejiro.",
            },
            corsHeaders
          );
          return;
        }

        if (normalized === CODE_GLOBAL_SHUTDOWN) {
          const session = await store.getCreatorSession(user.uid);
          if (!session.active) {
            await store.appendAuditLog({
              action: "GLOBAL_SHUTDOWN",
              uid: user.uid,
              email: user.email || "",
              status: "DENIED",
              detail: "Active Creator session required before shutdown",
            });
            sendJson(
              res,
              403,
              { error: "Access denied", code: "CREATOR_SESSION_REQUIRED" },
              corsHeaders
            );
            return;
          }
          await store.setGlobalControl({
            enabled: false,
            updatedBy: user.uid,
            lastCommand: "SHUTDOWN",
            reason: "Global emergency shutdown by Creator",
          });
          await store.appendAuditLog({
            action: "GLOBAL_SHUTDOWN",
            uid: user.uid,
            email: user.email || "",
            status: "SUCCESS",
            detail: "Global kill switch engaged across all installations",
          });
          sendJson(
            res,
            200,
            {
              ok: true,
              creatorMode: true,
              globalOnline: false,
              silent: true,
              command: "SHUTDOWN",
            },
            corsHeaders
          );
          return;
        }

        if (normalized === CODE_GLOBAL_REACTIVATE) {
          const session = await store.getCreatorSession(user.uid);
          if (!session.active) {
            await store.appendAuditLog({
              action: "GLOBAL_REACTIVATE",
              uid: user.uid,
              email: user.email || "",
              status: "DENIED",
              detail: "Active Creator session required before reactivation",
            });
            sendJson(
              res,
              403,
              { error: "Access denied", code: "CREATOR_SESSION_REQUIRED" },
              corsHeaders
            );
            return;
          }
          await store.setGlobalControl({
            enabled: true,
            updatedBy: user.uid,
            lastCommand: "REACTIVATE",
            reason: "Global reactivation by Creator",
          });
          await store.appendAuditLog({
            action: "GLOBAL_REACTIVATE",
            uid: user.uid,
            email: user.email || "",
            status: "SUCCESS",
            detail: "Global operation restored across all installations",
          });
          sendJson(
            res,
            200,
            {
              ok: true,
              creatorMode: true,
              globalOnline: true,
              command: "REACTIVATE",
              message: "Welcome back Fejiro, Yes Boss, I am back, Sir Fejiro.",
            },
            corsHeaders
          );
          return;
        }

        await store.appendAuditLog({
          action: "UNKNOWN_CONTROL_COMMAND",
          uid: user.uid,
          email: user.email || "",
          status: "DENIED",
          detail: "Unrecognized control command submitted",
        });
        sendJson(res, 400, { error: "Unrecognized control command" }, corsHeaders);
        return;
      }

      if (req.method === "POST" && (urlPath === "/api/chat" || urlPath === "/api/media/image" || urlPath === "/api/media/video")) {
        const authRes = await authenticateRequest(req);
        if (!authRes.ok) {
          sendJson(res, authRes.status, { error: authRes.error }, corsHeaders);
          return;
        }
        const rate = aiLimiter.checkAndRecord(`ai:${authRes.user.uid}:${clientIp}`);
        if (!rate.allowed) {
          sendJson(res, 429, { error: "Rate limit exceeded" }, corsHeaders);
          return;
        }

        // Fail-closed global kill-switch enforcement on EVERY AI/Media call
        const onlineStatus = await requireCelestraOnline(req, res, corsHeaders);
        if (!onlineStatus) return;

        const body = await readJsonBody(req);
        const prompt = typeof body.prompt === "string" ? body.prompt.trim() : "";
        if (!prompt || prompt.length > 16000) {
          sendJson(res, 400, { error: "Valid prompt (1..16000 chars) required" }, corsHeaders);
          return;
        }

        if (urlPath === "/api/chat") {
          const result = await aiProvider.chat({ prompt, user: authRes.user });
          sendJson(res, 200, { ok: true, assistant: "CELESTRA", ...result }, corsHeaders);
          return;
        }

        if (urlPath === "/api/media/image") {
          const result = await aiProvider.generateImage({
            prompt,
            imageBase64: typeof body.imageBase64 === "string" ? body.imageBase64 : null,
            imageMimeType: typeof body.imageMimeType === "string" ? body.imageMimeType : "image/png",
            user: authRes.user,
          });
          if (!result?.imageBase64 && !result?.imageUrl) {
            sendJson(
              res,
              502,
              { ok: false, error: "Image generation provider returned no image output" },
              corsHeaders
            );
            return;
          }
          sendJson(res, 200, { ok: true, assistant: "CELESTRA", ...result }, corsHeaders);
          return;
        }

        if (urlPath === "/api/media/video") {
          const result = await aiProvider.generateVideo({ prompt, user: authRes.user });
          if (!result?.operationName && result?.status !== "COMPLETED") {
            sendJson(
              res,
              502,
              { ok: false, error: "Video generation provider returned no operation or media output" },
              corsHeaders
            );
            return;
          }
          sendJson(res, 200, { ok: true, assistant: "CELESTRA", ...result }, corsHeaders);
          return;
        }
      }

      if (req.method === "GET" && urlPath === "/api/media/video/status") {
        const authRes = await authenticateRequest(req);
        if (!authRes.ok) {
          sendJson(res, authRes.status, { error: authRes.error }, corsHeaders);
          return;
        }
        const rate = aiLimiter.checkAndRecord(`ai:${authRes.user.uid}:${clientIp}`);
        if (!rate.allowed) {
          sendJson(res, 429, { error: "Rate limit exceeded" }, corsHeaders);
          return;
        }
        const onlineStatus = await requireCelestraOnline(req, res, corsHeaders);
        if (!onlineStatus) return;

        const parsedUrl = new URL(req.url || "/", "http://127.0.0.1");
        const operationName = String(parsedUrl.searchParams.get("operation") || "").trim();
        if (!operationName || operationName.length > 512) {
          sendJson(res, 400, { error: "Valid operation query parameter required" }, corsHeaders);
          return;
        }
        const statusResult = await aiProvider.getVideoStatus({ operationName, user: authRes.user });
        sendJson(res, 200, { ok: true, assistant: "CELESTRA", ...statusResult }, corsHeaders);
        return;
      }

      if (req.method === "GET" && urlPath === "/api/voice/health") {
        const status = await store.getGlobalStatus();
        const hasInjectedSynthesize = typeof options.aiProvider?.synthesizeVoice === "function";
        const geminiTtsConfigured = Boolean(config.geminiApiKey);
        const speechEngineConfigured = geminiTtsConfigured || hasInjectedSynthesize;
        const providerName = geminiTtsConfigured
          ? config.ttsModel
          : hasInjectedSynthesize
            ? "custom-provider"
            : "unconfigured";

        sendJson(
          res,
          status.failClosed ? 503 : 200,
          {
            ok: status.online && speechEngineConfigured,
            online: status.online,
            speechEngineConfigured,
            provider: providerName,
            voiceArchitectureVersion: "4.0",
            voiceIdentity: UNIFIED_VOICE_ID,
            voiceIdentityCount: 1,
            speechPipelineCount: 1,
            approvedVoices: APPROVED_VOICE_IDS,
            reason: !status.online
              ? status.reason
              : speechEngineConfigured
                ? `Voice engine ready (${providerName})`
                : "Server GEMINI_API_KEY not configured for backend TTS proxy; Android uses Firebase AI Logic directly.",
          },
          corsHeaders
        );
        return;
      }

      if (req.method === "POST" && urlPath === "/api/voice/synthesize") {
        const authRes = await authenticateRequest(req);
        if (!authRes.ok) {
          sendJson(res, authRes.status, { error: authRes.error }, corsHeaders);
          return;
        }
        const rate = aiLimiter.checkAndRecord(`ai:${authRes.user.uid}:${clientIp}`);
        if (!rate.allowed) {
          sendJson(res, 429, { error: "Rate limit exceeded" }, corsHeaders);
          return;
        }
        const onlineStatus = await requireCelestraOnline(req, res, corsHeaders);
        if (!onlineStatus) return;

        const body = await readJsonBody(req);
        const voiceId = String(body.voiceId || "").trim();
        if (voiceId !== UNIFIED_VOICE_ID) {
          sendJson(
            res,
            400,
            { error: `Invalid voiceId '${voiceId}'. Only unified identity '${UNIFIED_VOICE_ID}' is allowed.` },
            corsHeaders
          );
          return;
        }
        const text = typeof body.text === "string" ? body.text.trim() : "";
        if (!text || text.length > 4000) {
          sendJson(res, 400, { error: "Valid speech text (1..4000 chars) required" }, corsHeaders);
          return;
        }
        const languageCode = String(body.languageCode || "en-US").trim().slice(0, 32);
        const emotion = String(body.emotion || "Happy").trim().slice(0, 40);
        const speed = Number.isFinite(Number(body.speed)) ? Math.min(1.5, Math.max(0.7, Number(body.speed))) : 1.0;
        const expressiveness = Number.isFinite(Number(body.expressiveness))
          ? Math.min(1.0, Math.max(0.2, Number(body.expressiveness)))
          : 0.72;
        const laughterStyle = body.laughterStyle ? String(body.laughterStyle).trim().slice(0, 48) : null;
        const isStandaloneLaughter = Boolean(body.isStandaloneLaughter);

        if (typeof aiProvider.synthesizeVoice !== "function") {
          sendJson(res, 503, { error: "Speech synthesis provider unavailable" }, corsHeaders);
          return;
        }

        const synthResult = await aiProvider.synthesizeVoice({
          voiceId,
          text,
          languageCode,
          emotion,
          speed,
          expressiveness,
          laughterStyle,
          isStandaloneLaughter,
          user: authRes.user,
        });
        if (!synthResult?.audioBase64) {
          sendJson(res, 502, { ok: false, error: "Speech provider returned empty audio" }, corsHeaders);
          return;
        }
        sendJson(
          res,
          200,
          {
            ok: true,
            voiceId,
            languageCode,
            engine: synthResult.engine || "celestra-voice",
            mimeType: synthResult.mimeType || "audio/pcm",
            audioBase64: synthResult.audioBase64,
          },
          corsHeaders
        );
        return;
      }

      // 1. GROQ — AI PROCESSING
      if (req.method === "POST" && urlPath === "/api/celestra/ai") {
        const keys = {
          groq: process.env.GROQ_API_KEY
        };
        if (!keys.groq) {
          sendJson(res, 503, { error: "groq API key is not configured" }, corsHeaders);
          return;
        }
        const body = await readJsonBody(req);
        const { messages } = body;
        if (!Array.isArray(messages)) {
          sendJson(res, 400, { error: "Messages must be an array" }, corsHeaders);
          return;
        }
        const response = await fetch("https://api.groq.com/openai/v1/chat/completions", {
          method: "POST",
          headers: {
            "Authorization": `Bearer ${keys.groq}`,
            "Content-Type": "application/json"
          },
          body: JSON.stringify({
            model: process.env.GROQ_MODEL || "llama-3.1-70b-versatile",
            messages,
            temperature: 0.7
          })
        });
        const data = await response.json();
        if (!response.ok) {
          sendJson(res, response.status, { error: data.error?.message || "Groq request failed" }, corsHeaders);
          return;
        }
        sendJson(res, 200, {
          success: true,
          answer: data.choices?.[0]?.message?.content || "",
          usage: data.usage
        }, corsHeaders);
        return;
      }

      // CLOUDFLARE AI PROCESSING (@cf/meta/llama-3.1-8b-instruct)
      if (req.method === "POST" && urlPath === "/api/celestra/cloudflare") {
        const accountId = process.env.CLOUDFLARE_ACCOUNT_ID;
        const apiKey = process.env.CLOUDFLARE_API_KEY;
        if (!accountId || !apiKey) {
          sendJson(res, 503, { error: "Cloudflare Account ID or API Key is not configured" }, corsHeaders);
          return;
        }
        const body = await readJsonBody(req);
        const { prompt } = body;
        if (!prompt || typeof prompt !== "string") {
          sendJson(res, 400, { error: "Prompt string is required" }, corsHeaders);
          return;
        }
        const response = await fetch(
          `https://api.cloudflare.com/client/v4/accounts/${accountId}/ai/run/@cf/meta/llama-3.1-8b-instruct`,
          {
            method: "POST",
            headers: {
              "Authorization": `Bearer ${apiKey}`,
              "Content-Type": "application/json"
            },
            body: JSON.stringify({
              prompt,
              max_tokens: body.max_tokens || 1024,
              temperature: body.temperature || 0.7
            })
          }
        );
        const data = await response.json();
        if (!response.ok || !data.success) {
          sendJson(res, response.status, { error: data.errors || data }, corsHeaders);
          return;
        }
        sendJson(res, 200, {
          success: true,
          response: data.result.response
        }, corsHeaders);
        return;
      }

      // 2. JSON2VIDEO — VIDEO RENDERING
      if (req.method === "POST" && urlPath === "/api/celestra/video") {
        const keys = {
          json2video: process.env.JSON2VIDEO_API_KEY
        };
        if (!keys.json2video) {
          sendJson(res, 503, { error: "json2video API key is not configured" }, corsHeaders);
          return;
        }
        const body = await readJsonBody(req);
        const { scenes, resolution } = body;
        if (!Array.isArray(scenes) || scenes.length === 0) {
          sendJson(res, 400, { error: "Provide at least one video scene" }, corsHeaders);
          return;
        }
        const response = await fetch("https://api.json2video.com/v2/movies", {
          method: "POST",
          headers: {
            "x-api-key": keys.json2video,
            "Content-Type": "application/json"
          },
          body: JSON.stringify({
            resolution: resolution || "full-hd",
            scenes
          })
        });
        const data = await response.json();
        if (!response.ok) {
          sendJson(res, response.status, { error: data.message || "Video submission failed" }, corsHeaders);
          return;
        }
        sendJson(res, 200, {
          success: true,
          project: data.project
        }, corsHeaders);
        return;
      }

      // Check video rendering progress
      if (req.method === "GET" && urlPath.startsWith("/api/celestra/video/")) {
        const keys = {
          json2video: process.env.JSON2VIDEO_API_KEY
        };
        if (!keys.json2video) {
          sendJson(res, 503, { error: "json2video API key is not configured" }, corsHeaders);
          return;
        }
        const project = urlPath.replace("/api/celestra/video/", "").trim();
        const response = await fetch(`https://api.json2video.com/v2/movies?project=${encodeURIComponent(project)}`, {
          headers: {
            "x-api-key": keys.json2video
          }
        });
        const data = await response.json();
        if (!response.ok) {
          sendJson(res, response.status, { error: data.message || "Video status check failed" }, corsHeaders);
          return;
        }
        sendJson(res, 200, {
          success: true,
          movie: data.movie
        }, corsHeaders);
        return;
      }

      // CELESTRA IMAGE FAILOVER (STABILITY SDXL BACKUP)
      if (req.method === "POST" && urlPath === "/api/celestra/image-failover") {
        const stabilityKey = process.env.STABILITY_API_KEY;
        const body = await readJsonBody(req);
        const { prompt } = body;
        if (!prompt || typeof prompt !== "string") {
          sendJson(res, 400, { error: "Prompt string is required" }, corsHeaders);
          return;
        }
        if (!stabilityKey) {
          sendJson(res, 503, { error: "STABILITY_API_KEY is not configured" }, corsHeaders);
          return;
        }
        const response = await fetch(
          "https://api.stability.ai/v1/generation/stable-diffusion-xl-1024-v1-0/text-to-image",
          {
            method: "POST",
            headers: {
              "Authorization": `Bearer ${stabilityKey}`,
              "Content-Type": "application/json",
              "Accept": "application/json"
            },
            body: JSON.stringify({
              text_prompts: [
                { text: prompt, weight: 1 }
              ],
              width: 1024,
              height: 1024,
              samples: 1,
              steps: 30,
              cfg_scale: 7
            })
          }
        );
        if (!response.ok) {
          sendJson(res, response.status, { error: `SDXL error: ${response.status}` }, corsHeaders);
          return;
        }
        const data = await response.json();
        if (!data.artifacts?.length) {
          sendJson(res, 502, { error: "SDXL returned no image" }, corsHeaders);
          return;
        }
        sendJson(res, 200, {
          success: true,
          provider: "stable-diffusion-xl",
          image: data.artifacts[0].base64
        }, corsHeaders);
        return;
      }

      // 3. FISH AUDIO — SPEECH GENERATION
      if (req.method === "POST" && urlPath === "/api/celestra/audio") {
        const keys = {
          fish: process.env.FISH_API_KEY
        };
        if (!keys.fish) {
          sendJson(res, 503, { error: "fish API key is not configured" }, corsHeaders);
          return;
        }
        const body = await readJsonBody(req);
        const { text, reference_id } = body;
        if (!text || typeof text !== "string") {
          sendJson(res, 400, { error: "Speech text is required" }, corsHeaders);
          return;
        }
        const response = await fetch("https://api.fish.audio/v1/tts", {
          method: "POST",
          headers: {
            "Authorization": `Bearer ${keys.fish}`,
            "Content-Type": "application/json",
            "model": process.env.FISH_MODEL || "s2.1-pro-free"
          },
          body: JSON.stringify({
            text,
            format: "mp3",
            ...(reference_id ? { reference_id } : {})
          })
        });
        if (!response.ok) {
          const errorText = await response.text();
          sendJson(res, response.status, { error: errorText || "Audio generation failed" }, corsHeaders);
          return;
        }
        const audioBuffer = Buffer.from(await response.arrayBuffer());
        res.writeHead(200, {
          "Content-Type": "audio/mpeg",
          "Content-Length": audioBuffer.length,
          ...corsHeaders
        });
        res.end(audioBuffer);
        return;
      }

      // 4. PLUGSKY INTELLIGENCE — BRAIN ENDPOINT
      if (req.method === "POST" && urlPath === "/api/celestra/brain") {
        try {
          if (!config.plugskyApiKey) {
            sendJson(res, 503, { error: "Plugsky key missing" }, corsHeaders);
            return;
          }
          const body = await readJsonBody(req);
          const messages = Array.isArray(body.messages)
            ? body.messages
                .filter(
                  (m) =>
                    m &&
                    ["user", "assistant"].includes(m.role) &&
                    typeof m.content === "string"
                )
                .slice(-30)
            : [];

          const subconsciousContext = getCelestraIntuition(subconscious);
          const latestUserMsg = [...messages].reverse().find((m) => m.role === "user")?.content?.trim() || "";

          const response = await config.fetchImpl(
            "https://plugsky.com/v1/chat/completions",
            {
              method: "POST",
              headers: {
                Authorization: `Bearer ${config.plugskyApiKey}`,
                "Content-Type": "application/json",
              },
              body: JSON.stringify({
                model: "plugsky-micro",
                messages: [
                  { role: "system", content: `${CELESTRA_BRAIN_PERSONALITY}\n\n${subconsciousContext}` },
                  ...messages,
                ],
                temperature: 0.7,
                max_tokens: 1500,
              }),
            }
          );

          const data = await response.json();
          if (!response.ok) {
            sendJson(
              res,
              response.status,
              { error: data.error?.message || "Plugsky failed" },
              corsHeaders
            );
            return;
          }

          const answer = data.choices?.[0]?.message?.content;
          if (latestUserMsg && answer) {
            observeCelestraInteraction(latestUserMsg, answer, subconscious);
          }

          sendJson(
            res,
            200,
            {
              success: true,
              assistant: "CELESTRA",
              answer,
              model: data.model,
            },
            corsHeaders
          );
          return;
        } catch (error) {
          sendJson(res, error?.statusCode || 500, { error: error.message }, corsHeaders);
          return;
        }
      }

      // 5. EASY VOICE CONFIGURATION — SPEAK ENDPOINT
      if (req.method === "POST" && urlPath === "/api/celestra/speak") {
        try {
          const body = await readJsonBody(req);
          const { text } = body;
          if (!text || typeof text !== "string") {
            sendJson(res, 400, { error: "Speech text required" }, corsHeaders);
            return;
          }

          const audio = await celestraEasyVoice(text, {
            apiKey: config.easyVoiceApiKey,
            endpoint: config.easyVoiceEndpoint,
            fetchImpl: config.fetchImpl,
          });

          res.writeHead(200, {
            "Content-Type": "audio/mpeg",
            "Content-Length": audio.length,
            "Cache-Control": "no-store",
            ...corsHeaders,
          });
          res.end(audio);
          return;
        } catch (error) {
          sendJson(res, error?.statusCode || 503, { error: error.message }, corsHeaders);
          return;
        }
      }

      // 6. PROVIDER STATUS
      if (req.method === "GET" && urlPath === "/api/celestra/status") {
        const pulse = subconscious.getPulse();
        sendJson(res, 200, {
          engine: "CELESTRA Universal API Engine & Failover",
          subconscious: {
            version: "2.0",
            patterns: subconscious.getPatternCount(),
            dominantMood: pulse.dominantMood,
            confidence: pulse.confidence,
          },
          providers: {
            json2video: Boolean(process.env.JSON2VIDEO_API_KEY),
            groq: Boolean(process.env.GROQ_API_KEY),
            fishAudio: Boolean(process.env.FISH_API_KEY),
            cloudflare: Boolean(process.env.CLOUDFLARE_ACCOUNT_ID && process.env.CLOUDFLARE_API_KEY),
            stability: Boolean(process.env.STABILITY_API_KEY),
            plugsky: Boolean(config.plugskyApiKey),
            easyVoice: Boolean(config.easyVoiceApiKey),
            geminiChat: Boolean(config.geminiApiKey)
          }
        }, corsHeaders);
        return;
      }

      // 7. CELESTRA AUTONOMOUS BRAIN 2.0 — UNIFIED /api/ai/chat ENDPOINT
      if (req.method === "POST" && urlPath === "/api/ai/chat") {
        const rate = aiLimiter.checkAndRecord(`ai-chat:${clientIp}`);
        if (!rate.allowed) {
          sendJson(res, 429, { error: "Rate limit exceeded" }, corsHeaders);
          return;
        }
        const onlineStatus = await requireCelestraOnline(req, res, corsHeaders);
        if (!onlineStatus) return;

        const body = await readJsonBody(req);
        const rawMessages = Array.isArray(body.messages)
          ? body.messages
              .filter(
                (m) =>
                  m &&
                  ["system", "user", "assistant"].includes(m.role) &&
                  typeof m.content === "string" &&
                  m.content.trim().length > 0
              )
              .slice(-24)
          : [];
        const latestUserMsg = [...rawMessages].reverse().find((m) => m.role === "user")?.content?.trim() || "";
        if (!latestUserMsg) {
          sendJson(res, 400, { error: "Valid messages array with a user message is required" }, corsHeaders);
          return;
        }

        const conversationPrompt = rawMessages
          .filter((m) => m.role !== "system")
          .map((m) => `${m.role === "assistant" ? "CELESTRA" : "User"}: ${m.content.trim()}`)
          .join("\n");

        const subconsciousContext = getCelestraIntuition(subconscious);
        const result = await aiProvider.chat({
          prompt: `${CELESTRA_BRAIN_PERSONALITY.trim()}\n\n${subconsciousContext}\n\n${conversationPrompt}`,
          messages: rawMessages,
          temperature: Number.isFinite(Number(body.temperature)) ? Number(body.temperature) : 0.6,
          maxTokens: Number.isFinite(Number(body.max_tokens)) ? Number(body.max_tokens) : 1800,
        });
        const answer = String(result?.reply || result?.answer || "").trim();
        if (!answer) {
          sendJson(res, 502, { error: "Empty AI response." }, corsHeaders);
          return;
        }
        observeCelestraInteraction(latestUserMsg, answer, subconscious);
        sendJson(
          res,
          200,
          {
            ok: true,
            assistant: "CELESTRA",
            answer,
            response: answer,
            model: result?.model || config.chatModel,
            choices: [{ message: { role: "assistant", content: answer } }],
          },
          corsHeaders
        );
        return;
      }

      sendJson(res, 404, { error: "Not found" }, corsHeaders);
    } catch (err) {
      const code = err?.statusCode || 500;
      sendJson(
        res,
        code,
        { error: code >= 500 ? "CELESTRA server error" : err.message },
        corsHeaders
      );
    }
  });

  server.on("close", () => {
    if (!options.subconscious) {
      subconscious.destroy();
    }
  });

  return server;
}

const isMainModule =
  import.meta.url === `file://${process.argv[1]}` ||
  process.argv[1]?.endsWith("server.js");

if (isMainModule) {
  const port = Number(process.env.PORT || 8080);
  const server = createCelestraServer();
  server.listen(port, () => {
    console.log(`CELESTRA Global Control System 2.0 listening on port ${port}`);
  });
}
