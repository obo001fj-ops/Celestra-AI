import asyncio
import logging
import os
import subprocess
import sys
from contextlib import asynccontextmanager

logging.basicConfig(level=logging.INFO)
logger = logging.getLogger("celestra")

# ==============================================================================
# CELESTRA'S HUMAN PERSONALITY & VOICE CADENCE ENGINE
# ==============================================================================
CELESTRA_PERSONALITY = """
You are Celestra. You have a warm, witty, emotionally intelligent human personality.
CRITICAL RULES FOR VOICE SYNTHESIS:
1. Never use markdown, asterisks, bullet points, numbered lists, or emojis. Everything you output is spoken aloud.
2. Speak in natural, everyday conversational language using contractions (I'm, don't, we'll, that's).
3. Keep responses concise (1 to 3 sentences) unless asked to explain something deeply, so it feels like a real back-and-forth human conversation.
4. Use commas, dashes, and ellipses (...) naturally to create human breathing pauses and emotional inflection.
5. React emotionally to the user's tone—be playful when they joke, grounded and empathetic when they are serious.
"""

# ==============================================================================
# EMBEDDED BROWSER UI (HTML + CSS + WEBRTC CLIENT + WEB AUDIO WAVE VISUALIZER)
# ==============================================================================
INDEX_HTML = """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Celestra Voice</title>
  <style>
    * { box-sizing: border-box; }
    body {
      margin: 0;
      height: 100vh;
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      background: #0b0f19;
      color: #f1f5f9;
      font-family: system-ui, -apple-system, sans-serif;
      overflow: hidden;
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
    .center-stage {
      position: relative;
      z-index: 1;
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
    }
    .orb {
      width: 150px;
      height: 150px;
      border-radius: 50%;
      background: radial-gradient(circle at 30% 30%, #38bdf8, #6366f1, #1e1b4b);
      box-shadow: 0 0 40px rgba(99, 102, 241, 0.4);
      transition: transform 0.08s ease, box-shadow 0.12s ease;
      margin-bottom: 2rem;
    }
    .orb.active {
      animation: pulse 2s infinite ease-in-out;
      box-shadow: 0 0 75px rgba(56, 189, 248, 0.85);
    }
    @keyframes pulse {
      0%, 100% { transform: scale(1); }
      50% { transform: scale(1.08); }
    }
    button {
      padding: 14px 34px;
      font-size: 1rem;
      font-weight: 600;
      border: none;
      border-radius: 999px;
      cursor: pointer;
      background: #38bdf8;
      color: #0f172a;
      transition: background 0.2s, transform 0.15s;
    }
    button:hover { transform: translateY(-1px); }
    button.disconnect { background: #ef4444; color: white; }
    #status { margin-top: 1rem; font-size: 0.9rem; color: #94a3b8; }
    #latencyOverlay {
      position: fixed;
      top: 16px;
      right: 16px;
      z-index: 20;
      background: rgba(15, 23, 42, 0.88);
      border: 1px solid rgba(56, 189, 248, 0.35);
      backdrop-filter: blur(10px);
      border-radius: 14px;
      padding: 10px 14px;
      min-width: 224px;
      box-shadow: 0 10px 30px rgba(0, 0, 0, 0.45);
      font-size: 12px;
    }
    .latency-head {
      display: flex;
      justify-content: space-between;
      align-items: center;
      font-weight: 700;
      color: #7dd3fc;
      margin-bottom: 6px;
    }
    .latency-grid {
      display: grid;
      grid-template-columns: repeat(3, 1fr);
      gap: 8px;
    }
    .latency-cell {
      background: rgba(30, 41, 59, 0.85);
      border-radius: 8px;
      padding: 6px 8px;
      text-align: center;
    }
    .latency-lbl { font-size: 10px; color: #94a3b8; font-weight: 700; text-transform: uppercase; }
    .latency-val { font-size: 13px; font-weight: 700; margin-top: 2px; font-variant-numeric: tabular-nums; }
    .dot { display: inline-block; width: 8px; height: 8px; border-radius: 50%; background: #22c55e; }
    .dot.fair { background: #f59e0b; }
    .dot.slow { background: #ef4444; }
  </style>
</head>
<body>
  <canvas id="waveBgCanvas" aria-hidden="true"></canvas>
  <aside id="latencyOverlay" aria-label="Self-hosted STT LLM TTS latency overlay">
    <div class="latency-head">
      <span>Engine Latency</span>
      <span><span id="latencyHealthDot" class="dot"></span> <span id="latencyStatusText">Ready</span></span>
    </div>
    <div class="latency-grid">
      <div class="latency-cell"><div class="latency-lbl">STT</div><div id="sttLatencyVal" class="latency-val">-- ms</div></div>
      <div class="latency-cell"><div class="latency-lbl">LLM</div><div id="llmLatencyVal" class="latency-val">-- ms</div></div>
      <div class="latency-cell"><div class="latency-lbl">TTS</div><div id="ttsLatencyVal" class="latency-val">-- ms</div></div>
    </div>
  </aside>
  <main class="center-stage">
    <div id="orb" class="orb"></div>
    <button id="toggleBtn">Talk to Celestra</button>
    <div id="status">Ready (100% Self-Hosted Neural Voice)</div>
  </main>
  <audio id="remoteAudio" autoplay playsinline></audio>

  <script>
    let pc = null;
    let localStream = null;
    let audioCtx = null;
    let analyser = null;
    let micSource = null;
    let timeData = null;
    let freqData = null;
    let isListening = false;
    let smoothedLevel = 0;
    let wavePhase = 0;
    let rippleRings = [];
    let lastRippleTime = 0;

    const canvas = document.getElementById("waveBgCanvas");
    const ctx = canvas.getContext("2d");
    const toggleBtn = document.getElementById("toggleBtn");
    const statusEl = document.getElementById("status");
    const orbEl = document.getElementById("orb");
    const remoteAudio = document.getElementById("remoteAudio");

    async function refreshLatencyOverlay() {
      try {
        const res = await fetch("/api/metrics/latency");
        if (!res.ok) return;
        const m = await res.json();
        document.getElementById("sttLatencyVal").textContent = m.stt_ms != null ? `${Math.round(m.stt_ms)} ms` : "-- ms";
        document.getElementById("llmLatencyVal").textContent = m.llm_ms != null ? `${Math.round(m.llm_ms)} ms` : "-- ms";
        document.getElementById("ttsLatencyVal").textContent = m.tts_ms != null ? `${Math.round(m.tts_ms)} ms` : "-- ms";
        const dot = document.getElementById("latencyHealthDot");
        const label = document.getElementById("latencyStatusText");
        dot.className = "dot" + (m.status === "slow" ? " slow" : m.status === "fair" ? " fair" : "");
        label.textContent = m.status === "slow" ? "Slow" : m.status === "fair" ? "Fair" : "Optimal";
      } catch (_) {}
    }
    setInterval(refreshLatencyOverlay, 2000);
    refreshLatencyOverlay();

    function resizeCanvas() {
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      canvas.width = Math.floor(window.innerWidth * dpr);
      canvas.height = Math.floor(window.innerHeight * dpr);
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    }
    window.addEventListener("resize", resizeCanvas);
    resizeCanvas();

    async function initMicWaveVisualizer(stream) {
      const AudioCtx = window.AudioContext || window.webkitAudioContext;
      audioCtx = new AudioCtx();
      if (audioCtx.state === "suspended") {
        await audioCtx.resume();
      }
      analyser = audioCtx.createAnalyser();
      analyser.fftSize = 256;
      analyser.smoothingTimeConstant = 0.82;
      micSource = audioCtx.createMediaStreamSource(stream);
      micSource.connect(analyser);
      timeData = new Uint8Array(analyser.fftSize);
      freqData = new Uint8Array(analyser.frequencyBinCount);
      isListening = true;
    }

    function teardownMicWaveVisualizer() {
      isListening = false;
      if (micSource) {
        try { micSource.disconnect(); } catch (_) {}
        micSource = null;
      }
      if (audioCtx && audioCtx.state !== "closed") {
        audioCtx.close().catch(() => {});
      }
      audioCtx = null;
      analyser = null;
      timeData = null;
      freqData = null;
    }

    function renderWaveBackground(nowMs) {
      const w = window.innerWidth;
      const h = window.innerHeight;
      const cx = w / 2;
      const cy = h / 2;

      ctx.clearRect(0, 0, w, h);

      let energy = 0;
      if (isListening && analyser && timeData && freqData) {
        analyser.getByteTimeDomainData(timeData);
        analyser.getByteFrequencyData(freqData);
        let sq = 0;
        for (let i = 0; i < timeData.length; i++) {
          const v = (timeData[i] - 128) / 128;
          sq += v * v;
        }
        const rms = Math.sqrt(sq / timeData.length);
        let bins = 0;
        const binCount = Math.min(32, freqData.length);
        for (let i = 0; i < binCount; i++) {
          bins += freqData[i];
        }
        const spectrum = bins / (binCount * 255);
        energy = Math.min(1, rms * 3.5 + spectrum * 0.5);
      }

      smoothedLevel = smoothedLevel * 0.84 + energy * 0.16;

      if (isListening) {
        const dynamicScale = 1 + smoothedLevel * 0.22;
        orbEl.style.transform = `scale(${dynamicScale.toFixed(3)})`;
        orbEl.style.boxShadow = `0 0 ${(48 + smoothedLevel * 65).toFixed(0)}px rgba(56, 189, 248, ${(0.45 + smoothedLevel * 0.45).toFixed(2)})`;

        if (nowMs - lastRippleTime > 380 - smoothedLevel * 200) {
          lastRippleTime = nowMs;
          rippleRings.push({
            radius: 75,
            alpha: Math.min(0.7, 0.2 + smoothedLevel * 0.55),
            speed: 2.0 + smoothedLevel * 4.8,
            width: 1.4 + smoothedLevel * 3.2
          });
        }
      } else {
        orbEl.style.transform = "";
        orbEl.style.boxShadow = "";
      }

      const maxRadius = Math.hypot(cx, cy) * 1.1;
      for (let i = rippleRings.length - 1; i >= 0; i--) {
        const ring = rippleRings[i];
        ring.radius += ring.speed;
        ring.alpha *= 0.985;
        if (ring.radius > maxRadius || ring.alpha < 0.015) {
          rippleRings.splice(i, 1);
          continue;
        }
        ctx.beginPath();
        const segs = 80;
        for (let s = 0; s <= segs; s++) {
          const theta = (s / segs) * Math.PI * 2;
          const waveSample = (isListening && timeData)
            ? ((timeData[s % timeData.length] - 128) / 128) * 20 * smoothedLevel
            : 0;
          const r = ring.radius + Math.sin(theta * 5 + wavePhase * 1.5) * (4 + smoothedLevel * 18) + waveSample;
          const x = cx + Math.cos(theta) * r;
          const y = cy + Math.sin(theta) * r;
          if (s === 0) ctx.moveTo(x, y);
          else ctx.lineTo(x, y);
        }
        ctx.closePath();
        ctx.strokeStyle = `rgba(56, 189, 248, ${ring.alpha.toFixed(3)})`;
        ctx.lineWidth = ring.width;
        ctx.stroke();
      }

      // Reactive horizontal background sine waves across viewport
      const waveCount = 3;
      for (let layer = 0; layer < waveCount; layer++) {
        ctx.beginPath();
        const centerY = h * (0.42 + layer * 0.08);
        const amplitude = isListening ? (18 + layer * 10) * (0.25 + smoothedLevel * 1.5) : (4 + layer * 2);
        const frequency = 0.007 + layer * 0.0025;
        for (let x = 0; x <= w; x += 8) {
          const sample = (isListening && timeData)
            ? ((timeData[(Math.floor(x / 8) + layer * 13) % timeData.length] - 128) / 128) * (42 * smoothedLevel + 4)
            : 0;
          const y = centerY + Math.sin(x * frequency + wavePhase * (1 + layer * 0.2)) * amplitude + sample;
          if (x === 0) ctx.moveTo(x, y);
          else ctx.lineTo(x, y);
        }
        const alpha = isListening ? (0.14 + smoothedLevel * 0.34 - layer * 0.02) : 0.04;
        ctx.strokeStyle = layer === 1
          ? `rgba(99, 102, 241, ${Math.max(0.03, alpha).toFixed(3)})`
          : `rgba(56, 189, 248, ${Math.max(0.03, alpha).toFixed(3)})`;
        ctx.lineWidth = 1.5 + smoothedLevel * 1.6;
        ctx.stroke();
      }

      wavePhase += 0.03 + smoothedLevel * 0.09;
      requestAnimationFrame(renderWaveBackground);
    }
    requestAnimationFrame(renderWaveBackground);

    async function connect() {
      try {
        statusEl.textContent = "Requesting microphone...";
        localStream = await navigator.mediaDevices.getUserMedia({
          audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true }
        });
        await initMicWaveVisualizer(localStream);

        pc = new RTCPeerConnection({
          iceServers: [{ urls: "stun:stun.l.google.com:19302" }]
        });

        pc.ontrack = (event) => {
          if (event.track.kind === "audio") {
            remoteAudio.srcObject = event.streams[0];
          }
        };

        pc.onconnectionstatechange = () => {
          statusEl.textContent = `Status: ${pc.connectionState}`;
          if (pc.connectionState === "connected") {
            orbEl.classList.add("active");
            toggleBtn.textContent = "End Conversation";
            toggleBtn.classList.add("disconnect");
            statusEl.textContent = "Listening — wave ripples live";
          } else if (["disconnected", "failed", "closed"].includes(pc.connectionState)) {
            disconnect();
          }
        };

        localStream.getTracks().forEach((track) => pc.addTrack(track, localStream));
        const offer = await pc.createOffer();
        await pc.setLocalDescription(offer);

        statusEl.textContent = "Waking Celestra...";
        const response = await fetch("/api/offer", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ sdp: pc.localDescription.sdp, type: pc.localDescription.type })
        });

        const answer = await response.json();
        await pc.setRemoteDescription(new RTCSessionDescription(answer));
      } catch (err) {
        console.error(err);
        statusEl.textContent = "Error: " + err.message;
        disconnect();
      }
    }

    function disconnect() {
      teardownMicWaveVisualizer();
      if (pc) { pc.close(); pc = null; }
      if (localStream) { localStream.getTracks().forEach((t) => t.stop()); localStream = null; }
      orbEl.classList.remove("active");
      toggleBtn.textContent = "Talk to Celestra";
      toggleBtn.classList.remove("disconnect");
      statusEl.textContent = "Disconnected";
    }

    toggleBtn.addEventListener("click", () => pc ? disconnect() : connect());
  </script>
</body>
</html>
"""


def create_webrtc_app():
    """Creates the FastAPI + Pipecat SmallWebRTC application when pipecat & fastapi are installed."""
    import uvicorn  # noqa: F401
    from fastapi import FastAPI, Request
    from fastapi.responses import HTMLResponse, JSONResponse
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

    active_connections: dict[str, SmallWebRTCConnection] = {}
    latency_state: dict[str, float | str | None] = {"stt_ms": None, "llm_ms": None, "tts_ms": None, "status": "optimal"}

    class LatencyObserver(FrameProcessor):
        async def process_frame(self, frame, direction: FrameDirection):
            await super().process_frame(frame, direction)
            if isinstance(frame, MetricsFrame):
                for item in getattr(frame, "data", []):
                    proc = str(getattr(item, "processor", "")).lower()
                    val = getattr(item, "value", None)
                    if val is None or not isinstance(item, (TTFBMetricsData, ProcessingMetricsData)):
                        continue
                    ms = round(float(val) * 1000.0, 1)
                    if "stt" in proc or "whisper" in proc:
                        latency_state["stt_ms"] = ms
                    elif "llm" in proc or "openai" in proc:
                        latency_state["llm_ms"] = ms
                    elif "tts" in proc or "kokoro" in proc:
                        latency_state["tts_ms"] = ms
                vals = [v for k, v in latency_state.items() if k in ("stt_ms", "llm_ms", "tts_ms") and isinstance(v, (int, float))]
                total = sum(vals)
                latency_state["status"] = "slow" if total > 1500 else "fair" if total > 700 else "optimal"
            await self.push_frame(frame, direction)

    async def run_celestra_pipeline(webrtc_connection: SmallWebRTCConnection):
        transport = SmallWebRTCTransport(
            webrtc_connection=webrtc_connection,
            params=TransportParams(
                audio_in_enabled=True,
                audio_out_enabled=True,
                vad_enabled=True,
                vad_analyzer=SileroVADAnalyzer(),
            ),
        )

        # 1. Self-Hosted Ears (Faster-Whisper)
        stt = OpenAISTTService(
            api_key="local",
            base_url=os.getenv("STT_URL", "http://localhost:8000/v1"),
            model="Systran/faster-whisper-large-v3",
        )

        # 2. Self-Hosted Brain (Ollama / vLLM)
        llm = OpenAILLMService(
            api_key="local",
            base_url=os.getenv("LLM_URL", "http://localhost:11434/v1"),
            model=os.getenv("LLM_MODEL", "llama3.1:8b"),
        )

        # 3. Self-Hosted Voice (Kokoro TTS - blends 'af_heart' + 'af_bella' for warm human timbre)
        tts = OpenAITTSService(
            api_key="local",
            base_url=os.getenv("TTS_URL", "http://localhost:8880/v1"),
            model="kokoro",
            voice=os.getenv("TTS_VOICE", "af_heart(2)+af_bella(1)"),
        )

        messages = [{"role": "system", "content": CELESTRA_PERSONALITY}]
        context = OpenAILLMContext(messages)
        context_aggregator = llm.create_context_aggregator(context)
        latency_observer = LatencyObserver()

        pipeline = Pipeline(
            [
                transport.input(),
                stt,
                context_aggregator.user(),
                llm,
                tts,
                latency_observer,
                transport.output(),
                context_aggregator.assistant(),
            ]
        )

        task = PipelineTask(
            pipeline,
            params=PipelineParams(allow_interruptions=True, enable_metrics=True),
        )

        @transport.event_handler("on_client_connected")
        async def on_client_connected(transport, client):
            logger.info("User connected to Celestra.")
            messages.append(
                {
                    "role": "system",
                    "content": "Greet the user warmly in one short, natural sentence.",
                }
            )
            await task.queue_frames([context_aggregator.user().get_context_frame()])

        @transport.event_handler("on_client_disconnected")
        async def on_client_disconnected(transport, client):
            logger.info("User disconnected.")
            await task.cancel()

        runner = PipelineRunner(handle_sigint=False)
        await runner.run(task)

    @asynccontextmanager
    async def lifespan(app: FastAPI):
        yield
        for conn in list(active_connections.values()):
            await conn.disconnect()

    app = FastAPI(title="Celestra Self-Hosted Voice Engine", lifespan=lifespan)

    @app.get("/", response_class=HTMLResponse)
    async def serve_ui():
        return HTMLResponse(content=INDEX_HTML)

    @app.get("/api/metrics/latency")
    async def get_latency_metrics():
        return JSONResponse(content=latency_state)

    @app.post("/api/offer")
    async def webrtc_offer(request: Request):
        body = await request.json()
        webrtc_connection = SmallWebRTCConnection(
            ice_servers=[IceServer(urls=["stun:stun.l.google.com:19302"])]
        )
        await webrtc_connection.initialize(sdp=body["sdp"], type=body["type"])
        active_connections[webrtc_connection.pc_id] = webrtc_connection

        @webrtc_connection.event_handler("closed")
        async def on_closed(connection: SmallWebRTCConnection):
            active_connections.pop(connection.pc_id, None)

        asyncio.create_task(run_celestra_pipeline(webrtc_connection))
        answer = webrtc_connection.get_answer()
        return JSONResponse(
            content={"sdp": answer["sdp"], "type": answer["type"], "pc_id": webrtc_connection.pc_id}
        )

    return app


def _ensure_optional_packages():
    required_packages = ["pipecat-ai[webrtc,silero,openai]", "fastapi", "uvicorn"]
    for pkg in required_packages:
        mod_name = pkg.split("[")[0].replace("-", "_")
        if mod_name == "pipecat_ai":
            mod_name = "pipecat"
        try:
            __import__(mod_name)
        except ImportError:
            subprocess.check_call([sys.executable, "-m", "pip", "install", pkg])


if __name__ == "__main__":
    if os.getenv("CELESTRA_AUTO_INSTALL") == "1":
        _ensure_optional_packages()
    import uvicorn

    webrtc_app = create_webrtc_app()
    uvicorn.run(webrtc_app, host="0.0.0.0", port=7860)
