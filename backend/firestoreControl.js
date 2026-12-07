import crypto from "node:crypto";
import fs from "node:fs";

function base64UrlEncode(input) {
  const buf = Buffer.isBuffer(input) ? input : Buffer.from(input, "utf8");
  return buf
    .toString("base64")
    .replace(/=/g, "")
    .replace(/\+/g, "-")
    .replace(/\//g, "_");
}

function toFirestoreValue(val) {
  if (val === null || val === undefined) return { nullValue: null };
  if (typeof val === "boolean") return { booleanValue: val };
  if (typeof val === "number") {
    return Number.isInteger(val) ? { integerValue: String(val) } : { doubleValue: val };
  }
  if (val instanceof Date) return { timestampValue: val.toISOString() };
  if (typeof val === "string") return { stringValue: val };
  if (Array.isArray(val)) return { arrayValue: { values: val.map(toFirestoreValue) } };
  if (typeof val === "object") {
    const fields = {};
    for (const [k, v] of Object.entries(val)) {
      if (v !== undefined) fields[k] = toFirestoreValue(v);
    }
    return { mapValue: { fields } };
  }
  return { stringValue: String(val) };
}

function fromFirestoreValue(v) {
  if (!v || typeof v !== "object") return null;
  if ("nullValue" in v) return null;
  if ("booleanValue" in v) return v.booleanValue;
  if ("integerValue" in v) return Number(v.integerValue);
  if ("doubleValue" in v) return Number(v.doubleValue);
  if ("timestampValue" in v) return v.timestampValue;
  if ("stringValue" in v) return v.stringValue;
  if ("arrayValue" in v) return (v.arrayValue.values || []).map(fromFirestoreValue);
  if ("mapValue" in v) return decodeDocumentFields(v.mapValue.fields || {});
  return null;
}

function decodeDocumentFields(fields = {}) {
  const out = {};
  for (const [k, v] of Object.entries(fields)) {
    out[k] = fromFirestoreValue(v);
  }
  return out;
}

function encodeDocumentFields(obj = {}) {
  const fields = {};
  for (const [k, v] of Object.entries(obj)) {
    if (v !== undefined) {
      fields[k] = toFirestoreValue(v);
    }
  }
  return { fields };
}

export class FirestoreRestControlStore {
  constructor({ projectId, databaseId, serviceAccountJson, credentialsPath }) {
    this.projectId = projectId;
    this.databaseId = databaseId;
    this.serviceAccount = this._loadServiceAccount(serviceAccountJson, credentialsPath);
    this.cachedAccessToken = null;
    this.tokenExpiresAt = 0;
  }

  _loadServiceAccount(inlineJson, credentialsPath) {
    if (inlineJson && inlineJson.trim().startsWith("{")) {
      return JSON.parse(inlineJson);
    }
    if (credentialsPath && fs.existsSync(credentialsPath)) {
      return JSON.parse(fs.readFileSync(credentialsPath, "utf8"));
    }
    return null;
  }

  async _getAccessToken() {
    const now = Date.now();
    if (this.cachedAccessToken && now < this.tokenExpiresAt - 30_000) {
      return this.cachedAccessToken;
    }

    if (this.serviceAccount) {
      const iat = Math.floor(now / 1000);
      const exp = iat + 3600;
      const header = base64UrlEncode(JSON.stringify({ alg: "RS256", typ: "JWT" }));
      const claimSet = base64UrlEncode(
        JSON.stringify({
          iss: this.serviceAccount.client_email,
          scope: "https://www.googleapis.com/auth/datastore",
          aud: "https://oauth2.googleapis.com/token",
          exp,
          iat,
        })
      );
      const signer = crypto.createSign("RSA-SHA256");
      signer.update(`${header}.${claimSet}`);
      const sig = base64UrlEncode(signer.sign(this.serviceAccount.private_key));
      const assertion = `${header}.${claimSet}.${sig}`;

      const tokenRes = await fetch("https://oauth2.googleapis.com/token", {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded" },
        body: new URLSearchParams({
          grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
          assertion,
        }),
      });
      if (!tokenRes.ok) {
        throw new Error(`Service account OAuth error: HTTP ${tokenRes.status}`);
      }
      const data = await tokenRes.json();
      this.cachedAccessToken = data.access_token;
      this.tokenExpiresAt = now + (data.expires_in || 3600) * 1000;
      return this.cachedAccessToken;
    }

    // Cloud Run / GCE metadata server fallback
    const metaRes = await fetch(
      "http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default/token",
      { headers: { "Metadata-Flavor": "Google" } }
    );
    if (!metaRes.ok) {
      throw new Error("No Firestore server credentials available (set FIREBASE_SERVICE_ACCOUNT_JSON or Cloud Run SA)");
    }
    const metaData = await metaRes.json();
    this.cachedAccessToken = metaData.access_token;
    this.tokenExpiresAt = now + (metaData.expires_in || 3600) * 1000;
    return this.cachedAccessToken;
  }

  _docUrl(docPath) {
    const cleanPath = docPath.replace(/^\/+/, "");
    return `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(
      this.projectId
    )}/databases/${encodeURIComponent(this.databaseId)}/documents/${cleanPath}`;
  }

  async _getDoc(docPath) {
    const token = await this._getAccessToken();
    const res = await fetch(this._docUrl(docPath), {
      headers: { Authorization: `Bearer ${token}` },
    });
    if (res.status === 404) return null;
    if (!res.ok) {
      throw new Error(`Firestore GET ${docPath} failed: HTTP ${res.status}`);
    }
    const json = await res.json();
    return decodeDocumentFields(json.fields || {});
  }

  async _setDoc(docPath, data) {
    const token = await this._getAccessToken();
    const res = await fetch(this._docUrl(docPath), {
      method: "PATCH",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify(encodeDocumentFields(data)),
    });
    if (!res.ok) {
      const txt = await res.text();
      throw new Error(`Firestore PATCH ${docPath} failed: HTTP ${res.status} ${txt}`);
    }
    const json = await res.json();
    return decodeDocumentFields(json.fields || {});
  }

  async getGlobalStatus() {
    try {
      const doc = await this._getDoc("system/control");
      if (!doc) {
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
      const online = doc.enabled === true;
      return {
        online,
        exists: true,
        failClosed: false,
        reason: doc.reason || (online ? "CELESTRA online" : "Shut down by Creator"),
        updatedAt: doc.updatedAt || null,
        updatedBy: doc.updatedBy || null,
        lastCommand: doc.lastCommand || null,
      };
    } catch (err) {
      return {
        online: false,
        exists: false,
        failClosed: true,
        reason: `Cloud control verification failed (fail-closed): ${err.message}`,
        updatedAt: null,
        updatedBy: null,
        lastCommand: null,
      };
    }
  }

  async isAdminUser(uid) {
    if (!uid) return false;
    try {
      const doc = await this._getDoc(`admins/${uid}`);
      return Boolean(doc && (doc.role === "owner" || doc.role === "admin"));
    } catch {
      return false;
    }
  }

  async setCreatorSession(uid, { active, ttlMs = 15 * 60 * 1000 }) {
    const now = new Date();
    const expiresAt = new Date(now.getTime() + (active ? ttlMs : 0));
    return await this._setDoc(`creatorSessions/${uid}`, {
      uid,
      active: Boolean(active),
      activatedAt: now,
      expiresAt,
    });
  }

  async getCreatorSession(uid) {
    const doc = await this._getDoc(`creatorSessions/${uid}`);
    if (!doc) return { active: false };
    const expiresMs = doc.expiresAt ? new Date(doc.expiresAt).getTime() : 0;
    const isFresh = doc.active === true && Number.isFinite(expiresMs) && expiresMs > Date.now();
    return {
      ...doc,
      active: isFresh,
    };
  }

  async setGlobalControl({ enabled, updatedBy, lastCommand, reason }) {
    return await this._setDoc("system/control", {
      enabled: Boolean(enabled),
      updatedBy,
      updatedAt: new Date(),
      lastCommand,
      reason,
    });
  }

  async appendAuditLog({ action, uid, email, status, detail }) {
    const id = `log_${Date.now()}_${crypto.randomUUID().slice(0, 8)}`;
    return await this._setDoc(`auditLogs/${id}`, {
      action,
      uid,
      email: email || "",
      status,
      detail: String(detail || "").slice(0, 500),
      createdAt: new Date(),
    });
  }

  async upsertInstallationHeartbeat({ uid, installationId, platform, appVersion, observedEnabled }) {
    const path = `users/${uid}/installations/${installationId}`;
    const existing = await this._getDoc(path);
    const now = new Date();
    return await this._setDoc(path, {
      uid,
      installationId,
      platform: String(platform || "unknown").slice(0, 40),
      appVersion: String(appVersion || "1.0").slice(0, 32),
      observedEnabled: Boolean(observedEnabled),
      lastSeenAt: now,
      createdAt: existing?.createdAt ? new Date(existing.createdAt) : now,
    });
  }
}
