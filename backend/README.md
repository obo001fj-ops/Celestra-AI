# CELESTRA AI — Global Control System 2.0 Backend

Central Node.js 22 cloud control server backed by Firebase Auth and Cloud Firestore (`gen-lang-client-0125479303` / database `ai-studio-android-celestra-0791c9e3-fbf9-4e1c-9d31-67a449f4d7d9`).

## Features
- **Cryptographic Firebase Auth + Verified Owner Gate**: Verifies Firebase RS256 ID tokens against Google X.509 certificates and requires verified owner privileges (`admin: true`, verified `obo001fj@gmail.com`, or `/admins/{uid}`).
- **All 4 Existing CELESTRA Owner Commands** (`POST /api/control/command`):
  - `fj morning` -> Opens time-limited Creator Session (`creatorSessions/{uid}`, 15m TTL)
  - `starjude` -> Exits Creator Session to Guest Mode
  - `starjude overide` -> Requires active Creator Session -> flips `system/control.enabled = false` globally
  - `fj morning overide` -> Requires active Creator Session -> flips `system/control.enabled = true` globally
- **Fail-Closed Enforcement**: `/api/chat`, `/api/media/image`, `/api/media/video` return `503` whenever `system/control` is `false`, missing, or unreachable.
- **Multi-Installation Heartbeat**: `POST /api/installations/sync` records installation sync telemetry under `/users/{uid}/installations/{installationId}`.

## Run & Test Locally (Node 22+)
```bash
cd backend
npm test
```

## Deploy to Cloud Run
1. Copy `.env.example` to `.env` or set environment variables in Cloud Run / Secret Manager (`GEMINI_API_KEY`, `CELESTRA_ALLOWED_ORIGINS`, optional `FIREBASE_SERVICE_ACCOUNT_JSON` if not using default Cloud Run service account with `roles/datastore.user`).
2. Deploy:
```bash
gcloud run deploy celestra-global-control \
  --source ./backend \
  --region us-central1 \
  --allow-unauthenticated
```
3. Add the resulting HTTPS URL to `CELESTRA_API_URL` in the Android Secrets panel / `.env` so all Android installations also route status/control/proxy calls through your Cloud Run hub alongside real-time Firestore snapshots.
