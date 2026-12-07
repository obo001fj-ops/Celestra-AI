# CELESTRA AI — Unified Six-Voice Multilingual Architecture: Compatibility Assessment & Deployment Guide

## 1. Compatibility Assessment of Pre-Existing Codebase
Inspection of the existing CELESTRA AI project identified the following components and issues before migration:

| Area | Existing File(s) | Findings Before Upgrade | Action Taken |
| :--- | :--- | :--- | :--- |
| Six Approved Voices | `CelestraPersonalityEngine.kt` (`CelestraVoiceProfile`) | Six IDs (`celestra_aura`, `nova`, `calm`, `classic`, `celestra_live`, `orion`) existed with `geminiVoiceName`, pitch, and speed, but shared generic personality prompts instead of distinct per-voice conversational/humour/laughter/rhythm/social styles. | Preserved all 6 exact enum IDs & `geminiVoiceName` mappings; bound each voice permanently to a distinct `VoicePersonalityBlueprint`. |
| Central Speech Routing | `CelestraViewModel.kt`, `VoiceManager.kt`, `CelestraLiveVoiceClient.kt` | `speakAnswerIfEnabled()` routed normal chat replies to Gemini TTS -> Android TTS fallback, **but** `speakText()`, `speakAstrelText()`, `analyzeCameraSnapshot()`, and `speakMovieNarration()` bypassed it by calling `voiceManager.speak(...)` directly. `stopSpeaking()` also bypassed live/Gemini audio cancellation. | Migrated all speech callers through `UnifiedVoiceController`. |
| Voice Identity Protection | `VoiceManager.kt` (`selectMatchingSystemVoice`, `applyProfileToEngine`) | Legacy Android TTS iterated installed device voices per locale and fell back to `voices.firstOrNull()` or `Locale.US`, allowing silent cross-gender or unrelated voice substitution across languages. | Preserved rollback copy in `docs/rollback/VoiceManager.legacy.kt.bak`. Gated Android offline TTS strictly behind `VoiceIdentityGuard` so incompatible/uninstalled voices or unsupported languages fail honestly instead of silently switching speakers. |
| Provider Abstraction & Backend Autonomy | `CelestraLiveVoiceClient.kt`, `CelestraCloudBackendClient.kt`, `backend/server.js` | Speech synthesis was coupled directly to `Firebase.ai` inside `CelestraViewModel` with no backend `/api/voice/synthesize` or open-weight TTS adapter interface. | Added `SpeechGenerationAdapter`, `CelestraCloudOpenWeightSpeechAdapter`, `FirebaseGeminiSpeechAdapter`, `GuardedOfflineSpeechAdapter`, plus `/api/voice/synthesize` and `/api/voice/health` in `backend/server.js`. |
| Voice Settings UI | `CelestraSettingsDialog.kt` | Contained basic 6-voice radio list under `"3. Voice & Personality (6 Voices)"` without per-voice personality breakdown or per-voice preview buttons. | Upgraded cleanly into **`3. CELESTRA VOICE STUDIO (6 Voices)`** preserving all existing `testTag`s and regional/language preference controls. |

## 2. Open-Weight Speech Model Evaluation & Infrastructure Status
> **Honest Infrastructure Disclosure:** External GPU/open-weight inference servers are **NOT** pre-deployed in this sandbox. Backend routes and adapters are fully implemented and tested against mock HTTP upstreams in `backend/server.test.js`, ready for connection once an inference URL is configured.

Candidate open-weight models compatible with `CELESTRA_SPEECH_ENGINE_URL`:
1. **Kokoro-82M / Kokoro-ONNX**: Ultra-low latency (~90–250ms first chunk), lightweight CPU/small-GPU footprint, Apache-2.0 license. Strong English/European support; **weak/unsupported** for Yoruba, Igbo, Hausa, Urhobo, and Nigerian Pidgin unless paired with a multilingual model.
2. **Coqui XTTS-v2 / Fish-Speech 1.5 / Chatterbox**: Supports multi-speaker voice cloning/identity preservation across multiple languages and expressive prosody/laughter tags. Higher VRAM (4–8GB+ GPU), CC-BY-NC / Apache/MIT depending on weights (verify commercial license before production). Best suited when fine-tuned or prompted on West African / Nigerian English & multilingual speakers.
3. **Firebase AI Logic (`gemini-3.1-flash-tts-preview` & `gemini-3.1-flash-live-preview`)**: Currently active zero-API-key-in-client default via App Check for multilingual expressive prosody and genuine non-verbal human laughter across the 6 mapped Gemini voices (`Sulafat`, `Zephyr`, `Vindemiatrix`, `Puck`, `Aoede`, `Orus`).

## 3. Environment Variables & Configuration
In `backend/.env` (see `backend/.env.example`):
- `GEMINI_API_KEY`: Server-side Gemini key if using backend `/api/voice/synthesize` Gemini audio fallback (never placed in Android source code).
- `GEMINI_TTS_MODEL`: Defaults to `gemini-3.1-flash-tts-preview`.
- `CELESTRA_SPEECH_ENGINE_URL`: Optional HTTPS URL to your self-hosted open-weight speech microservice accepting JSON `{ voiceId, text, languageCode, emotion, speed, expressiveness, laughterStyle, isStandaloneLaughter }` and returning `{ audioBase64, mimeType, engine }`.
- `CELESTRA_SPEECH_ENGINE_API_KEY`: Optional Bearer secret sent by the backend to your private speech microservice.

On Android (`.env` / Secrets Panel):
- `CELESTRA_API_URL`: Optional URL to the CELESTRA Node backend (`backend/server.js`). When unset, Android cleanly uses Firebase AI Logic (`Firebase.ai` + App Check) online and guarded Android `TextToSpeech` offline.
