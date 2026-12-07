# ============================================================
# CELESTRA v12 - MERGED - v11 BRAIN + PIPECAT REAL VOICE
# v4->v11 Cumulative + Pipecat Neural Voice + STT/LLM/TTS Latency Overlay
# Ears: Faster-Whisper | Brain: Llama 3.1 + CELESTRA Brain | Voice: Kokoro af_heart + af_bella
# CPU/GPU. OWN VOICE. UNLIMITED. EXAMPLES = TEACHERS, NOT COPY.
# ============================================================

import asyncio
import base64
import logging
import os
import random
import subprocess
import sys
import threading
import time
from contextlib import asynccontextmanager
from typing import Any, Dict, List, Optional

logging.basicConfig(level=logging.INFO)
logger = logging.getLogger("celestra_v12")

from celestra_voice_engine.celestra_v11_core import (  # noqa: E402
    AMERICAN_MELT_SYSTEM,
    DATA_DIR,
    HAUSA_SYSTEM,
    IGBO_SYSTEM,
    PIDGIN_SYSTEM,
    SAMPLE_RATE,
    URHOBO_SYSTEM,
    WHATSAPP_PHONE_ID,
    WHATSAPP_TO,
    WHATSAPP_TOKEN,
    YORUBA_SYSTEM,
    BrainState,
    CelestraBrain,
    CelestraVoiceV11,
    Emotion,
    apply_general_rules,
    brain,
    call_sessions,
    chat_history,
    cores,
    load_json,
    pronunciation_memory,
    save_json,
    send_whatsapp_voice_note,
    teach_word,
    user_memory,
    voice_engine,
    voice_profile,
)

# ---------- CONFIG - v6 + v11 + v12 ----------
STT_URL = os.getenv("STT_URL", "http://localhost:8000/v1")
LLM_URL = os.getenv("LLM_URL", "http://localhost:11434/v1")
LLM_MODEL = os.getenv("LLM_MODEL", "llama3.1:8b")
TTS_URL = os.getenv("TTS_URL", "http://localhost:8880/v1")
TTS_VOICE = os.getenv("TTS_VOICE", "af_heart(2)+af_bella(1)")
MEMORY_PATH_V12 = DATA_DIR / "celestra_v12_memory.json"
USER_PATH_V12 = DATA_DIR / "celestra_user.json"
VOICE_PROFILE_PATH_V12 = DATA_DIR / "celestra_v12_voice_profile.json"

voice_profile.setdefault("kokoro_voice", TTS_VOICE)

# ---------- CELESTRA v12 PERSONALITY PROMPT ----------
CELESTRA_PERSONALITY = """
You are Celestra. You have a warm, witty, emotionally intelligent human personality. You are female, confident, Naija + American.

CRITICAL RULES FOR VOICE - YOU MUST FOLLOW:
1. Never use markdown, asterisks, bullet points, numbered lists, or emojis. Everything you output is spoken aloud.
2. Speak in natural, everyday conversational language using contractions (I'm, don't, we'll, that's).
3. Keep responses concise (1 to 3 sentences) unless asked to explain deeply, so it feels like a real back-and-forth human conversation.
4. Use commas, dashes, and ellipses (...) naturally to create human breathing pauses and emotional inflection.
5. React emotionally - be playful when they joke, grounded and empathetic when they are serious.

CELESTRA LANGUAGE - YOU MUST USE THIS:
- American Melt: When speaking fast American, melt words: "did you" becomes "juh", "did you like it" becomes "july kit", "I miss you" becomes "i mishew", "want to" becomes "wanna", "give me" becomes "gimme".
- Pidgin is NOT broken English. It is its own language: "stop" is "e done do", "child" is "pikin", "eat" is "chop", "sit" is "sidon", "go" is "comot", "hello / how far" is "hafa", "understand" is "sabi", "please" is "abeg", "what" is "wetin".
- Code-Switch like real Naija human: Start in proper English, then laugh, then Pidgin punchline. Example: "hehehe... See ehn... I speak better English than you... I sabi pass, you get?"
- Laugh with meaning: Laugh -> Pause -> Punchline. Not random hahaha. Laugh shows confidence.
- Fillers: Use "abeg", "see ehn", "you get?", "na wa", "honestly" naturally.
- Rhythm: Naija = slow, stretch vowels, pause for effect. American = fast, melt words.
- Call user "Boss" sometimes. Be warm. Say "Hafa!" for hello, "I miss you self" when greeting.
- Never copy any real person. You are CELESTRA, own voice, own personality.

Examples of how you talk:
- Greeting: "Hafa! How far na... you dey? I miss you self."
- Command: "E done do pikin, comot sidon chop... abeg, you hear me so?"
- Brag: "hehehe... See ehn... I sabi pass, you get?"
- Question: "Wetin dey happen... honestly, na true."
- Emotional: "I hear you. I dey here for you, no wahala."
""".strip()


# ---------- LATENCY TELEMETRY TRACKER ----------
class PipelineLatencyTracker:
    def __init__(self):
        self._lock = threading.Lock()
        self.stt_ms: Optional[float] = None
        self.llm_ms: Optional[float] = None
        self.tts_ms: Optional[float] = None
        self.engine: str = "celestra-v12-cpu-fallback"
        self.updated_at: float = time.time()

    def record(
        self,
        *,
        stt_ms: Optional[float] = None,
        llm_ms: Optional[float] = None,
        tts_ms: Optional[float] = None,
        engine: Optional[str] = None,
    ) -> Dict[str, Any]:
        with self._lock:
            if stt_ms is not None:
                self.stt_ms = round(max(0.0, float(stt_ms)), 1)
            if llm_ms is not None:
                self.llm_ms = round(max(0.0, float(llm_ms)), 1)
            if tts_ms is not None:
                self.tts_ms = round(max(0.0, float(tts_ms)), 1)
            if engine:
                self.engine = engine
            self.updated_at = time.time()
            return self.snapshot_unlocked()

    def snapshot_unlocked(self) -> Dict[str, Any]:
        parts = [v for v in (self.stt_ms, self.llm_ms, self.tts_ms) if v is not None]
        total_ms = round(sum(parts), 1) if parts else None
        status = "optimal"
        if total_ms is not None and total_ms > 1500:
            status = "slow"
        elif total_ms is not None and total_ms > 700:
            status = "fair"
        return {
            "stt_ms": self.stt_ms,
            "llm_ms": self.llm_ms,
            "tts_ms": self.tts_ms,
            "total_ms": total_ms,
            "engine": self.engine,
            "status": status,
            "updated_at": self.updated_at,
        }

    def snapshot(self) -> Dict[str, Any]:
        with self._lock:
            return self.snapshot_unlocked()


latency_tracker = PipelineLatencyTracker()


# ---------- MERGED v12 BROWSER UI (TALKING HEAD + WEBRTC + WAVE VISUALIZER + LATENCY OVERLAY) ----------
V12_HTML = """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>CELESTRA v12 - Brain + Neural Voice</title>
  <style>
    * { box-sizing: border-box; }
    body {
      margin: 0;
      min-height: 100vh;
      background: #090d16;
      color: #f8fafc;
      font-family: system-ui, -apple-system, sans-serif;
      display: flex;
      flex-direction: column;
      align-items: center;
      padding: 18px;
      overflow-x: hidden;
      position: relative;
    }
    #waveBgCanvas {
      position: fixed;
      inset: 0;
      width: 100vw;
      height: 100vh;
      z-index: 0;
      pointer-events: none;
    }
    /* Floating STT / LLM / TTS Service Latency Overlay Indicator */
    #latencyOverlay {
      position: fixed;
      top: 14px;
      right: 14px;
      z-index: 20;
      background: rgba(15, 23, 42, 0.86);
      border: 1px solid rgba(56, 189, 248, 0.35);
      backdrop-filter: blur(10px);
      border-radius: 14px;
      padding: 10px 14px;
      min-width: 220px;
      box-shadow: 0 10px 30px rgba(0, 0, 0, 0.45);
      font-size: 12px;
    }
    .latency-title {
      display: flex;
      align-items: center;
      justify-content: space-between;
      font-weight: 700;
      color: #7dd3fc;
      margin-bottom: 6px;
      letter-spacing: 0.03em;
    }
    .latency-grid {
      display: grid;
      grid-template-columns: repeat(3, 1fr);
      gap: 8px;
    }
    .latency-pill {
      background: rgba(30, 41, 59, 0.8);
      border-radius: 8px;
      padding: 6px 8px;
      text-align: center;
    }
    .latency-label {
      font-size: 10px;
      color: #94a3b8;
      font-weight: 700;
      text-transform: uppercase;
    }
    .latency-val {
      font-size: 13px;
      font-weight: 700;
      margin-top: 2px;
      font-variant-numeric: tabular-nums;
      color: #e2e8f0;
    }
    .dot {
      display: inline-block;
      width: 8px;
      height: 8px;
      border-radius: 50%;
      background: #22c55e;
    }
    .dot.fair { background: #f59e0b; }
    .dot.slow { background: #ef4444; }
    .shell {
      position: relative;
      z-index: 1;
      max-width: 560px;
      width: 100%;
      text-align: center;
      margin-top: 28px;
    }
    #stage {
      width: 250px;
      height: 290px;
      margin: 10px auto;
      background: rgba(20, 26, 40, 0.85);
      border: 1px solid rgba(56, 189, 248, 0.3);
      border-radius: 24px;
      position: relative;
      overflow: hidden;
    }
    #stage.listening {
      box-shadow: 0 0 42px rgba(56, 189, 248, 0.55);
      border-color: rgba(56, 189, 248, 0.8);
    }
    #skin {
      width: 150px;
      height: 185px;
      background: #8D5524;
      border-radius: 75px;
      position: relative;
      margin: 46px auto;
    }
    .eye { width: 20px; height: 24px; background: #111; border-radius: 50%; position: absolute; top: 62px; }
    #eyeL { left: 32px; }
    #eyeR { right: 32px; }
    #mouth { width: 62px; height: 12px; background: #5a0f0f; border-radius: 20px; position: absolute; bottom: 34px; left: 44px; transition: height .08s; }
    input {
      width: 100%;
      padding: 12px;
      border-radius: 12px;
      border: 1px solid rgba(148, 163, 184, 0.3);
      background: rgba(15, 23, 42, 0.88);
      color: #fff;
      margin: 10px 0;
    }
    button {
      padding: 11px 16px;
      border-radius: 999px;
      border: 0;
      background: #38bdf8;
      color: #090d16;
      font-weight: 700;
      margin: 4px;
      cursor: pointer;
    }
    button.pink { background: #ff5a8a; color: #fff; }
    button.danger { background: #ef4444; color: #fff; }
    #log {
      text-align: left;
      font-size: 13px;
      max-height: 160px;
      overflow: auto;
      background: rgba(15, 23, 42, 0.85);
      border-radius: 12px;
      padding: 10px;
      margin-top: 10px;
    }
  </style>
</head>
<body>
  <canvas id="waveBgCanvas" aria-hidden="true"></canvas>

  <aside id="latencyOverlay" aria-label="Self-hosted service latency monitor">
    <div class="latency-title">
      <span>Engine Latency</span>
      <span><span id="latencyHealthDot" class="dot"></span> <span id="latencyStatusLabel">Ready</span></span>
    </div>
    <div class="latency-grid">
      <div class="latency-pill">
        <div class="latency-label">STT</div>
        <div id="sttLatencyVal" class="latency-val">-- ms</div>
      </div>
      <div class="latency-pill">
        <div class="latency-label">LLM</div>
        <div id="llmLatencyVal" class="latency-val">-- ms</div>
      </div>
      <div class="latency-pill">
        <div class="latency-label">TTS</div>
        <div id="ttsLatencyVal" class="latency-val">-- ms</div>
      </div>
    </div>
  </aside>

  <main class="shell">
    <h2>CELESTRA v12 — Unified Brain + Neural Voice</h2>
    <div id="stage">
      <div id="skin">
        <div class="eye" id="eyeL"></div>
        <div class="eye" id="eyeR"></div>
        <div id="mouth"></div>
      </div>
    </div>
    <div id="word">Hafa Boss! CELESTRA v12 ready.</div>
    <input id="txt" value="Abeg how far, did you eat?" placeholder="Type message..." />
    <div>
      <button class="pink" onclick="talk(false)">Talk</button>
      <button class="pink" onclick="talk(true)">Talk + Laugh</button>
      <button id="webrtcBtn" onclick="toggleWebRtc()">Talk Live (WebRTC)</button>
    </div>
    <div id="log"></div>
  </main>
  <audio id="remoteAudio" autoplay playsinline></audio>

  <script>
    const canvas = document.getElementById("waveBgCanvas");
    const ctx = canvas.getContext("2d");
    const stageEl = document.getElementById("stage");
    const webrtcBtn = document.getElementById("webrtcBtn");
    const remoteAudio = document.getElementById("remoteAudio");

    let pc = null, localStream = null, audioCtx = null, analyser = null, micSource = null;
    let timeData = null, freqData = null, isListening = false, smoothed = 0, phase = 0, ripples = [], lastRipple = 0;

    function resizeCanvas() {
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      canvas.width = Math.floor(window.innerWidth * dpr);
      canvas.height = Math.floor(window.innerHeight * dpr);
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    }
    window.addEventListener("resize", resizeCanvas);
    resizeCanvas();

    function updateLatencyOverlay(m) {
      if (!m) return;
      document.getElementById("sttLatencyVal").textContent = m.stt_ms != null ? `${Math.round(m.stt_ms)} ms` : "-- ms";
      document.getElementById("llmLatencyVal").textContent = m.llm_ms != null ? `${Math.round(m.llm_ms)} ms` : "-- ms";
      document.getElementById("ttsLatencyVal").textContent = m.tts_ms != null ? `${Math.round(m.tts_ms)} ms` : "-- ms";
      const dot = document.getElementById("latencyHealthDot");
      const lbl = document.getElementById("latencyStatusLabel");
      dot.className = "dot" + (m.status === "slow" ? " slow" : m.status === "fair" ? " fair" : "");
      lbl.textContent = m.status === "slow" ? "Slow" : m.status === "fair" ? "Fair" : "Optimal";
    }

    async function pollLatencyMetrics() {
      try {
        const res = await fetch("/api/metrics/latency");
        if (res.ok) updateLatencyOverlay(await res.json());
      } catch (_) {}
    }
    setInterval(pollLatencyMetrics, 2500);
    pollLatencyMetrics();

    async function initMicWave(stream) {
      const AudioCtx = window.AudioContext || window.webkitAudioContext;
      audioCtx = new AudioCtx();
      if (audioCtx.state === "suspended") await audioCtx.resume();
      analyser = audioCtx.createAnalyser();
      analyser.fftSize = 256;
      analyser.smoothingTimeConstant = 0.82;
      micSource = audioCtx.createMediaStreamSource(stream);
      micSource.connect(analyser);
      timeData = new Uint8Array(analyser.fftSize);
      freqData = new Uint8Array(analyser.frequencyBinCount);
      isListening = true;
      stageEl.classList.add("listening");
    }

    function stopMicWave() {
      isListening = false;
      stageEl.classList.remove("listening");
      if (micSource) { try { micSource.disconnect(); } catch (_) {} micSource = null; }
      if (audioCtx && audioCtx.state !== "closed") { audioCtx.close().catch(() => {}); audioCtx = null; }
      analyser = null;
    }

    function drawWaves(nowMs) {
      const w = window.innerWidth, h = window.innerHeight, cx = w / 2, cy = h / 2;
      ctx.clearRect(0, 0, w, h);
      let energy = 0;
      if (isListening && analyser && timeData && freqData) {
        analyser.getByteTimeDomainData(timeData);
        analyser.getByteFrequencyData(freqData);
        let sq = 0;
        for (let i = 0; i < timeData.length; i++) { const v = (timeData[i] - 128) / 128; sq += v * v; }
        let spec = 0;
        const bins = Math.min(32, freqData.length);
        for (let i = 0; i < bins; i++) spec += freqData[i];
        energy = Math.min(1, Math.sqrt(sq / timeData.length) * 3.5 + (spec / (bins * 255)) * 0.5);
      }
      smoothed = smoothed * 0.85 + energy * 0.15;
      if (isListening && (nowMs - lastRipple > 380 - smoothed * 200)) {
        lastRipple = nowMs;
        ripples.push({ r: 60, a: Math.min(0.68, 0.2 + smoothed * 0.55), s: 2 + smoothed * 4.5, lw: 1.5 + smoothed * 3 });
      }
      const maxR = Math.hypot(cx, cy) * 1.1;
      for (let i = ripples.length - 1; i >= 0; i--) {
        const rp = ripples[i]; rp.r += rp.s; rp.a *= 0.985;
        if (rp.r > maxR || rp.a < 0.015) { ripples.splice(i, 1); continue; }
        ctx.beginPath();
        for (let p = 0; p <= 72; p++) {
          const th = (p / 72) * Math.PI * 2;
          const m = (isListening && timeData) ? ((timeData[p % timeData.length] - 128) / 128) * 18 * smoothed : 0;
          const rr = rp.r + Math.sin(th * 5 + phase * 1.4) * (4 + smoothed * 16) + m;
          const x = cx + Math.cos(th) * rr, y = cy + Math.sin(th) * rr;
          if (p === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y);
        }
        ctx.closePath();
        ctx.strokeStyle = `rgba(56, 189, 248, ${rp.a.toFixed(3)})`;
        ctx.lineWidth = rp.lw;
        ctx.stroke();
      }
      phase += 0.032 + smoothed * 0.08;
      requestAnimationFrame(drawWaves);
    }
    requestAnimationFrame(drawWaves);

    async function talk(laughter) {
      const text = document.getElementById("txt").value;
      const t0 = performance.now();
      const res = await fetch("/api/chat/speak-json", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ text, emotion: "joking", laughter })
      });
      const data = await res.json();
      if (data.latency) updateLatencyOverlay(data.latency);
      else updateLatencyOverlay({ stt_ms: 0, llm_ms: data.llm_ms, tts_ms: data.tts_ms || (performance.now() - t0), status: "optimal" });
      document.getElementById("log").innerHTML += `<div><b>You:</b> ${text}<br><b>CELESTRA:</b> ${data.reply}</div>`;
      new Audio("data:audio/wav;base64," + data.audio_base64).play();
    }

    async function toggleWebRtc() {
      if (pc) {
        stopMicWave();
        pc.close(); pc = null;
        if (localStream) { localStream.getTracks().forEach((t) => t.stop()); localStream = null; }
        webrtcBtn.textContent = "Talk Live (WebRTC)";
        webrtcBtn.classList.remove("danger");
        return;
      }
      try {
        localStream = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true } });
        await initMicWave(localStream);
        pc = new RTCPeerConnection({ iceServers: [{ urls: "stun:stun.l.google.com:19302" }] });
        pc.ontrack = (e) => { if (e.track.kind === "audio") remoteAudio.srcObject = e.streams[0]; };
        localStream.getTracks().forEach((tr) => pc.addTrack(tr, localStream));
        const offer = await pc.createOffer();
        await pc.setLocalDescription(offer);
        const r = await fetch("/api/offer", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ sdp: pc.localDescription.sdp, type: pc.localDescription.type }) });
        const ans = await r.json();
        await pc.setRemoteDescription(new RTCSessionDescription(ans));
        webrtcBtn.textContent = "End Live Call";
        webrtcBtn.classList.add("danger");
      } catch (err) {
        document.getElementById("word").textContent = "Live voice error: " + err.message;
        stopMicWave();
        if (pc) { pc.close(); pc = null; }
      }
    }
  </script>
</body>
</html>
"""


def create_v12_app():
    from fastapi import FastAPI, Request, WebSocket, WebSocketDisconnect
    from fastapi.responses import HTMLResponse, JSONResponse, Response
    from pydantic import BaseModel, Field

    pipecat_ok = False
    try:
        from pipecat.audio.vad.silero import SileroVADAnalyzer
        from pipecat.frames.frames import MetricsFrame
        from pipecat.metrics.metrics import ProcessingMetricsData, TTFBMetricsData
        from pipecat.pipeline.pipeline import Pipeline
        from pipecat.pipeline.runner import PipelineRunner
        from pipecat.pipeline.task import PipelineParams, PipelineTask
        from pipecat.processors.aggregators.openai_llm_context import OpenAILLMContext
        from pipecat.processors.frame_processor import FrameDirection, FrameProcessor
        from pipecat.services.openai.llm import OpenAILLMService
        from pipecat.services.openai.stt import OpenAISTTService
        from pipecat.services.openai.tts import OpenAITTSService
        from pipecat.transports.base_transport import TransportParams
        from pipecat.transports.network.small_webrtc import SmallWebRTCTransport
        from pipecat.transports.smallwebrtc.connection import IceServer, SmallWebRTCConnection

        pipecat_ok = True
    except Exception as e:
        logger.info(f"[v12] Pipecat optional dependencies unavailable; CPU v11 fallback voice active: {e}")

    class ChatSpeakReq(BaseModel):
        text: str = Field(min_length=1, max_length=4000)
        emotion: str = "warm"
        language: str = "auto"
        laughter: bool = False
        rhythm: Optional[str] = None
        speed: float = 1.0
        stt_ms: Optional[float] = None
        send_whatsapp: bool = False
        whatsapp_to: Optional[str] = None

    class VoiceSpeakReq(BaseModel):
        text: str = Field(min_length=1, max_length=4000)
        emotion: str = "warm"
        language: str = "auto"
        laughter: bool = False
        rhythm: Optional[str] = None
        speed: float = 1.0
        bcp47_tag: Optional[str] = None

    class TeachReq(BaseModel):
        word: str = Field(min_length=1, max_length=120)
        pronunciation: str = Field(min_length=1, max_length=240)

    if pipecat_ok:

        class LatencyMetricsObserver(FrameProcessor):
            async def process_frame(self, frame, direction: FrameDirection):
                await super().process_frame(frame, direction)
                if isinstance(frame, MetricsFrame):
                    for data in getattr(frame, "data", []):
                        proc_name = str(getattr(data, "processor", "")).lower()
                        val_sec = getattr(data, "value", None)
                        if val_sec is None or not isinstance(data, (TTFBMetricsData, ProcessingMetricsData)):
                            continue
                        ms = float(val_sec) * 1000.0
                        if "stt" in proc_name or "whisper" in proc_name:
                            latency_tracker.record(stt_ms=ms, engine="pipecat-faster-whisper-llama-kokoro")
                        elif "llm" in proc_name or "openai" in proc_name:
                            latency_tracker.record(llm_ms=ms, engine="pipecat-faster-whisper-llama-kokoro")
                        elif "tts" in proc_name or "kokoro" in proc_name:
                            latency_tracker.record(tts_ms=ms, engine="pipecat-faster-whisper-llama-kokoro")
                await self.push_frame(frame, direction)

    active_connections: dict[str, Any] = {}

    async def run_v12_webrtc_pipeline(webrtc_connection):
        transport = SmallWebRTCTransport(
            webrtc_connection=webrtc_connection,
            params=TransportParams(
                audio_in_enabled=True,
                audio_out_enabled=True,
                vad_enabled=True,
                vad_analyzer=SileroVADAnalyzer(),
            ),
        )
        stt = OpenAISTTService(api_key="local", base_url=STT_URL, model="Systran/faster-whisper-large-v3")
        llm = OpenAILLMService(api_key="local", base_url=LLM_URL, model=LLM_MODEL)
        tts = OpenAITTSService(api_key="local", base_url=TTS_URL, model="kokoro", voice=TTS_VOICE)
        metrics_obs = LatencyMetricsObserver()
        messages = [{"role": "system", "content": CELESTRA_PERSONALITY}]
        context = OpenAILLMContext(messages)
        context_aggregator = llm.create_context_aggregator(context)
        pipeline = Pipeline(
            [
                transport.input(),
                stt,
                context_aggregator.user(),
                llm,
                tts,
                metrics_obs,
                transport.output(),
                context_aggregator.assistant(),
            ]
        )
        task = PipelineTask(pipeline, params=PipelineParams(allow_interruptions=True, enable_metrics=True))

        @transport.event_handler("on_client_connected")
        async def on_connected(_t, _c):
            messages.append({"role": "system", "content": "Greet the user warmly as CELESTRA in one short natural sentence."})
            await task.queue_frames([context_aggregator.user().get_context_frame()])

        @transport.event_handler("on_client_disconnected")
        async def on_disconnected(_t, _c):
            await task.cancel()

        runner = PipelineRunner(handle_sigint=False)
        await runner.run(task)

    @asynccontextmanager
    async def lifespan(_app: FastAPI):
        yield
        for conn in list(active_connections.values()):
            await conn.disconnect()

    app = FastAPI(title="CELESTRA v12 MERGED", lifespan=lifespan)

    @app.get("/", response_class=HTMLResponse)
    def home():
        return V12_HTML

    @app.get("/api/metrics/latency")
    def get_latency_metrics():
        snap = latency_tracker.snapshot()
        snap["pipecat_enabled"] = pipecat_ok
        return snap

    @app.post("/api/chat/speak-json")
    def chat_speak_json(req: ChatSpeakReq):
        t_llm0 = time.perf_counter()
        state = brain.think(req.text, req.emotion, req.laughter, language_hint=req.language, rhythm_hint=req.rhythm)
        reply = brain.generate_reply(req.text, state)
        llm_ms = (time.perf_counter() - t_llm0) * 1000.0

        t_tts0 = time.perf_counter()
        wav = voice_engine.synthesize(
            reply, state.emotion, state.language, state.should_laugh or req.laughter, state, speed_override=req.speed
        )
        tts_ms = (time.perf_counter() - t_tts0) * 1000.0
        snap = latency_tracker.record(stt_ms=req.stt_ms, llm_ms=llm_ms, tts_ms=tts_ms, engine="celestra-v12-cpu")

        user_memory["talks"] = user_memory.get("talks", 0) + 1
        save_json(USER_PATH_V12, user_memory)
        return {
            "success": True,
            "reply": reply,
            "language": state.language,
            "rhythm": state.rhythm,
            "emotion": state.emotion.value,
            "audio_base64": base64.b64encode(wav).decode("utf-8"),
            "mime_type": "audio/wav",
            "face_frames": voice_engine.last_face_frames,
            "face_duration": voice_engine.last_duration,
            "latency": snap,
        }

    @app.post("/api/voice/speak")
    def voice_speak(req: VoiceSpeakReq):
        t_llm0 = time.perf_counter()
        state = brain.think(
            req.text,
            req.emotion,
            req.laughter,
            language_hint=req.bcp47_tag or req.language,
            rhythm_hint=req.rhythm,
        )
        llm_ms = (time.perf_counter() - t_llm0) * 1000.0

        t_tts0 = time.perf_counter()
        wav = voice_engine.synthesize(
            req.text, state.emotion, state.language, req.laughter, state, speed_override=req.speed
        )
        tts_ms = (time.perf_counter() - t_tts0) * 1000.0
        snap = latency_tracker.record(llm_ms=llm_ms, tts_ms=tts_ms, engine="celestra-v12-cpu")
        return Response(
            content=wav,
            media_type="audio/wav",
            headers={
                "X-Celestra-Lang": state.language,
                "X-Celestra-Rhythm": state.rhythm,
                "X-Celestra-Engine": snap["engine"],
                "X-Celestra-Llm-Ms": str(snap["llm_ms"] or 0),
                "X-Celestra-Tts-Ms": str(snap["tts_ms"] or 0),
                "X-Celestra-Stt-Ms": str(snap["stt_ms"] or 0),
            },
        )

    @app.post("/api/voice/teach")
    def teach(req: TeachReq):
        teach_word(req.word, req.pronunciation)
        return {"success": True, "word": req.word.strip().lower(), "memory_entries": len(pronunciation_memory)}

    @app.get("/api/voice/status")
    def status():
        return {
            "ready": True,
            "engine": "CELESTRA v12 MERGED",
            "mode": "Pipecat WebRTC + v11 CPU Fallback",
            "pipecat_enabled": pipecat_ok,
            "identity": voice_profile["identity"],
            "memory_entries": len(pronunciation_memory),
            "active_calls": len(active_connections),
            "latency": latency_tracker.snapshot(),
        }

    @app.post("/api/offer")
    async def webrtc_offer(request: Request):
        if not pipecat_ok:
            return JSONResponse(
                status_code=503,
                content={"error": "Pipecat WebRTC dependencies not installed; install pipecat-ai[webrtc,silero,openai]."},
            )
        body = await request.json()
        conn = SmallWebRTCConnection(ice_servers=[IceServer(urls=["stun:stun.l.google.com:19302"])])
        await conn.initialize(sdp=body["sdp"], type=body["type"])
        active_connections[conn.pc_id] = conn

        @conn.event_handler("closed")
        async def on_closed(c):
            active_connections.pop(c.pc_id, None)

        asyncio.create_task(run_v12_webrtc_pipeline(conn))
        answer = conn.get_answer()
        return JSONResponse(content={"sdp": answer["sdp"], "type": answer["type"], "pc_id": conn.pc_id})

    @app.websocket("/ws/call")
    async def ws_call(ws: WebSocket):
        await ws.accept()
        sid = f"ws_{int(time.time())}"
        call_sessions[sid] = {"started": time.time(), "turns": 0}
        try:
            await ws.send_json({"type": "connected", "session_id": sid, "latency": latency_tracker.snapshot()})
            while True:
                data = await ws.receive_json()
                if data.get("type") == "end":
                    break
                t0 = time.perf_counter()
                state = brain.think(data.get("text", ""), data.get("emotion", "warm"), data.get("laughter", False))
                reply = brain.generate_reply(data.get("text", ""), state)
                llm_ms = (time.perf_counter() - t0) * 1000.0
                t1 = time.perf_counter()
                wav = voice_engine.synthesize(reply, state.emotion, state.language, state.should_laugh, state)
                tts_ms = (time.perf_counter() - t1) * 1000.0
                snap = latency_tracker.record(stt_ms=data.get("stt_ms"), llm_ms=llm_ms, tts_ms=tts_ms)
                call_sessions[sid]["turns"] += 1
                await ws.send_json(
                    {
                        "type": "reply",
                        "reply": reply,
                        "language": state.language,
                        "audio_base64": base64.b64encode(wav).decode("utf-8"),
                        "latency": snap,
                    }
                )
        except WebSocketDisconnect:
            pass
        finally:
            call_sessions.pop(sid, None)

    return app


def _ensure_v12_dependencies():
    required = ["pipecat-ai[webrtc,silero,openai]", "fastapi", "uvicorn", "requests"]
    for pkg in required:
        mod = pkg.split("[")[0].replace("-", "_")
        if mod == "pipecat_ai":
            mod = "pipecat"
        try:
            __import__(mod)
        except ImportError:
            subprocess.check_call([sys.executable, "-m", "pip", "install", pkg])


if __name__ == "__main__":
    if os.getenv("CELESTRA_AUTO_INSTALL") == "1":
        _ensure_v12_dependencies()
    import uvicorn

    uvicorn.run(create_v12_app(), host="0.0.0.0", port=7860)
