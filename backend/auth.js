import crypto from "node:crypto";

const GOOGLE_CERTS_URL =
  "https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com";

let cachedCerts = null;
let certsExpiresAt = 0;

function base64UrlDecodeToBuffer(str) {
  const normalized = str.replace(/-/g, "+").replace(/_/g, "/");
  const padLen = (4 - (normalized.length % 4)) % 4;
  return Buffer.from(normalized + "=".repeat(padLen), "base64");
}

function parseJsonPart(part) {
  return JSON.parse(base64UrlDecodeToBuffer(part).toString("utf8"));
}

async function fetchGooglePublicCerts() {
  const now = Date.now();
  if (cachedCerts && now < certsExpiresAt) {
    return cachedCerts;
  }
  const res = await fetch(GOOGLE_CERTS_URL);
  if (!res.ok) {
    throw new Error(`Failed to load Firebase public certs: HTTP ${res.status}`);
  }
  const cacheControl = res.headers.get("cache-control") || "";
  const maxAgeMatch = cacheControl.match(/max-age=(\d+)/i);
  const maxAgeSec = maxAgeMatch ? Number(maxAgeMatch[1]) : 3600;
  cachedCerts = await res.json();
  certsExpiresAt = now + maxAgeSec * 1000;
  return cachedCerts;
}

/**
 * Cryptographically verifies a Firebase Auth RS256 ID token against Google's X.509 certificates.
 */
export async function verifyFirebaseIdToken(idToken, projectId) {
  if (typeof idToken !== "string" || !idToken.trim()) {
    throw new Error("Missing Firebase ID token");
  }
  const parts = idToken.trim().split(".");
  if (parts.length !== 3) {
    throw new Error("Malformed JWT");
  }
  const [headerB64, payloadB64, signatureB64] = parts;
  const header = parseJsonPart(headerB64);
  const payload = parseJsonPart(payloadB64);

  if (header.alg !== "RS256" || !header.kid) {
    throw new Error("Unsupported JWT algorithm or missing key ID");
  }

  const certs = await fetchGooglePublicCerts();
  const certPem = certs[header.kid];
  if (!certPem) {
    throw new Error("Unknown signing key ID");
  }

  const signingInput = Buffer.from(`${headerB64}.${payloadB64}`, "utf8");
  const signature = base64UrlDecodeToBuffer(signatureB64);
  const verified = crypto.verify("RSA-SHA256", signingInput, certPem, signature);
  if (!verified) {
    throw new Error("Invalid token signature");
  }

  const nowSec = Math.floor(Date.now() / 1000);
  if (typeof payload.exp !== "number" || payload.exp <= nowSec) {
    throw new Error("Token expired");
  }
  if (typeof payload.iat !== "number" || payload.iat > nowSec + 300) {
    throw new Error("Token issued in the future");
  }
  if (payload.aud !== projectId) {
    throw new Error("Token audience mismatch");
  }
  if (payload.iss !== `https://securetoken.google.com/${projectId}`) {
    throw new Error("Token issuer mismatch");
  }
  if (typeof payload.sub !== "string" || !payload.sub.trim()) {
    throw new Error("Token missing subject UID");
  }

  return {
    uid: payload.sub,
    email: typeof payload.email === "string" ? payload.email : null,
    email_verified: payload.email_verified === true,
    admin: payload.admin === true,
    name: typeof payload.name === "string" ? payload.name : null,
  };
}

export async function isVerifiedCelestraOwner(user, store, ownerEmail) {
  if (!user || !user.uid) return false;
  if (user.admin === true) return true;
  if (
    ownerEmail &&
    typeof user.email === "string" &&
    user.email.toLowerCase() === ownerEmail.toLowerCase() &&
    user.email_verified === true
  ) {
    return true;
  }
  if (store && typeof store.isAdminUser === "function") {
    return await store.isAdminUser(user.uid);
  }
  return false;
}
