# ============================================================
# CELESTRA v11 - FASTAPI + WEBSOCKET SERVER
# Exposes v4->v11 cumulative API endpoints + /synthesize compat
# + Talking Head HTML with Web Audio API reactive wave background.
# ============================================================

import base64
import time
from typing import Dict, Optional

from fastapi import FastAPI, WebSocket, WebSocketDisconnect
from fastapi.responses import HTMLResponse, Response
from pydantic import BaseModel, Field

from celestra_voice_engine.celestra_v11_core import (
    AMERICAN_MELT_SYSTEM,
    PIDGIN_SYSTEM,
    TALKING_HEAD_HTML,
    USER_PATH,
    WHATSAPP_TO,
    WHATSAPP_TOKEN,
    brain,
    call_sessions,
    chat_history,
    cores,
    latency_tracker,
    pronunciation_memory,
    save_json,
    send_whatsapp_voice_note,
    teach_word,
    user_memory,
    voice_engine,
    voice_profile,
)

app = FastAPI(title="CELESTRA v11 CUMULATIVE v4->v11")


class ChatSpeakRequest(BaseModel):
    text: str = Field(min_length=1, max_length=4000)
    emotion: str = "warm"
    language: str = "auto"
    laughter: bool = False
    rhythm: Optional[str] = None
    speed: float = 1.0
    stt_ms: Optional[float] = None
    send_whatsapp: bool = False
    whatsapp_to: Optional[str] = None
    session_id: Optional[str] = None


class SpeakRequest(BaseModel):
    text: str = Field(min_length=1, max_length=4000)
    emotion: str = "warm"
    language: str = "auto"
    laughter: bool = False
    rhythm: Optional[str] = None
    speed: float = 1.0
    expressiveness: float = 0.72
    voice_identity: str = "CELESTRA_UNIFIED_VOICE"
    bcp47_tag: Optional[str] = None


class SynthesizeCompatRequest(BaseModel):
    voiceId: str = "celestra_unified_voice"
    text: str = Field(min_length=1, max_length=4000)
    languageCode: str = "en-US"
    emotion: str = "Happy"
    speed: float = 1.0
    expressiveness: float = 0.72
    laughterStyle: Optional[str] = None
    isStandaloneLaughter: bool = False


class TeachRequest(BaseModel):
    word: str = Field(min_length=1, max_length=120)
    pronunciation: str = Field(min_length=1, max_length=240)


class LearnExampleRequest(BaseModel):
    pattern: Dict[str, str]
    lesson: str


class CallStartRequest(BaseModel):
    user_name: Optional[str] = "Boss"
    language: Optional[str] = "auto"


@app.get("/", response_class=HTMLResponse)
def home():
    return TALKING_HEAD_HTML


@app.get("/api/metrics/latency")
def latency_metrics():
    return latency_tracker.snapshot()


@app.post("/api/chat/speak")
def chat_speak(req: ChatSpeakRequest):
    t_llm0 = time.perf_counter()
    state = brain.think(
        req.text,
        req.emotion,
        req.laughter,
        language_hint=req.language,
        rhythm_hint=req.rhythm,
    )
    reply = brain.generate_reply(req.text, state)
    llm_ms = (time.perf_counter() - t_llm0) * 1000.0

    t_tts0 = time.perf_counter()
    wav = voice_engine.synthesize(
        reply,
        state.emotion,
        state.language,
        state.should_laugh or req.laughter,
        state,
        speed_override=req.speed,
    )
    tts_ms = (time.perf_counter() - t_tts0) * 1000.0
    snap = latency_tracker.record(stt_ms=req.stt_ms, llm_ms=llm_ms, tts_ms=tts_ms, engine="celestra-v11-cpu")

    user_memory["talks"] = user_memory.get("talks", 0) + 1
    user_memory["last_language"] = state.language
    user_memory["last_reply"] = reply
    chat_history.append(
        {
            "user": req.text,
            "celestra": reply,
            "lang": state.language,
            "intent": state.intent,
            "time": time.time(),
        }
    )
    save_json(USER_PATH, user_memory)
    if req.send_whatsapp:
        to = req.whatsapp_to or user_memory.get("whatsapp") or WHATSAPP_TO
        send_whatsapp_voice_note(wav, to, caption=reply)
    return Response(
        content=wav,
        media_type="audio/wav",
        headers={
            "X-Celestra-Reply": reply[:300],
            "X-Celestra-Lang": state.language,
            "X-Celestra-Intent": state.intent,
            "X-Celestra-Rhythm": state.rhythm,
            "X-Celestra-Engine": snap["engine"],
            "X-Celestra-Stt-Ms": str(snap["stt_ms"] if snap["stt_ms"] is not None else 0),
            "X-Celestra-Llm-Ms": str(snap["llm_ms"] or 0),
            "X-Celestra-Tts-Ms": str(snap["tts_ms"] or 0),
            "Content-Disposition": "inline; filename=celestra_v11.wav",
        },
    )


@app.post("/api/chat/speak-json")
def chat_speak_json(req: ChatSpeakRequest):
    t_llm0 = time.perf_counter()
    state = brain.think(
        req.text,
        req.emotion,
        req.laughter,
        language_hint=req.language,
        rhythm_hint=req.rhythm,
    )
    reply = brain.generate_reply(req.text, state)
    llm_ms = (time.perf_counter() - t_llm0) * 1000.0

    t_tts0 = time.perf_counter()
    wav = voice_engine.synthesize(
        reply,
        state.emotion,
        state.language,
        state.should_laugh or req.laughter,
        state,
        speed_override=req.speed,
    )
    tts_ms = (time.perf_counter() - t_tts0) * 1000.0
    snap = latency_tracker.record(stt_ms=req.stt_ms, llm_ms=llm_ms, tts_ms=tts_ms, engine="celestra-v11-cpu")

    user_memory["talks"] = user_memory.get("talks", 0) + 1
    user_memory["last_language"] = state.language
    user_memory["last_reply"] = reply
    chat_history.append(
        {
            "user": req.text,
            "celestra": reply,
            "lang": state.language,
            "intent": state.intent,
            "time": time.time(),
        }
    )
    save_json(USER_PATH, user_memory)
    wa = None
    if req.send_whatsapp:
        to = req.whatsapp_to or user_memory.get("whatsapp") or WHATSAPP_TO
        wa = send_whatsapp_voice_note(wav, to, caption=reply)
    return {
        "success": True,
        "reply": reply,
        "language": state.language,
        "rhythm": state.rhythm,
        "intent": state.intent,
        "emotion": state.emotion.value,
        "face_emotion": state.face_emotion,
        "audio_base64": base64.b64encode(wav).decode("utf-8"),
        "mime_type": "audio/wav",
        "face_frames": getattr(voice_engine, "last_face_frames", []),
        "face_duration": getattr(voice_engine, "last_duration", 0),
        "whatsapp": wa,
        "talks": user_memory["talks"],
        "cores": state.cores_results,
        "latency": snap,
    }


@app.post("/api/voice/speak")
def speak(req: SpeakRequest):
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
        req.text,
        state.emotion,
        state.language,
        req.laughter,
        state,
        speed_override=req.speed,
    )
    tts_ms = (time.perf_counter() - t_tts0) * 1000.0
    snap = latency_tracker.record(llm_ms=llm_ms, tts_ms=tts_ms, engine="celestra-v11-cpu")
    return Response(
        content=wav,
        media_type="audio/wav",
        headers={
            "X-Celestra-Lang": state.language,
            "X-Celestra-Rhythm": state.rhythm,
            "X-Celestra-Engine": snap["engine"],
            "X-Celestra-Stt-Ms": str(snap["stt_ms"] if snap["stt_ms"] is not None else 0),
            "X-Celestra-Llm-Ms": str(snap["llm_ms"] or 0),
            "X-Celestra-Tts-Ms": str(snap["tts_ms"] or 0),
            "Content-Disposition": "inline; filename=celestra_v11.wav",
        },
    )


@app.post("/synthesize")
def synthesize_compat(req: SynthesizeCompatRequest):
    t_llm0 = time.perf_counter()
    state = brain.think(
        req.text,
        req.emotion,
        req.isStandaloneLaughter,
        language_hint=req.languageCode,
    )
    llm_ms = (time.perf_counter() - t_llm0) * 1000.0

    t_tts0 = time.perf_counter()
    wav = voice_engine.synthesize(
        req.text,
        state.emotion,
        state.language,
        req.isStandaloneLaughter,
        state,
        speed_override=req.speed,
    )
    tts_ms = (time.perf_counter() - t_tts0) * 1000.0
    snap = latency_tracker.record(llm_ms=llm_ms, tts_ms=tts_ms, engine="celestra-v11-cpu")
    return {
        "ok": True,
        "voiceId": req.voiceId,
        "languageCode": req.languageCode,
        "engine": snap["engine"],
        "mimeType": "audio/wav",
        "audioBase64": base64.b64encode(wav).decode("utf-8"),
        "latency": snap,
    }


@app.post("/api/whatsapp/send")
def whatsapp_send(req: ChatSpeakRequest):
    state = brain.think(req.text, req.emotion, req.laughter, language_hint=req.language, rhythm_hint=req.rhythm)
    reply = brain.generate_reply(req.text, state)
    wav = voice_engine.synthesize(reply, state.emotion, state.language, state.should_laugh or req.laughter, state)
    to = req.whatsapp_to or user_memory.get("whatsapp") or WHATSAPP_TO
    wa = send_whatsapp_voice_note(wav, to, caption=reply)
    return {"reply": reply, "language": state.language, "whatsapp": wa, "audio_len": len(wav)}


@app.get("/api/face/frames")
def face_frames():
    return {
        "face": "CELESTRA v11 Talking Head",
        "frames": getattr(voice_engine, "last_face_frames", []),
        "duration": getattr(voice_engine, "last_duration", 0),
        "voice_profile": voice_profile,
    }


@app.post("/api/call/start")
def call_start(req: CallStartRequest):
    import random

    sid = f"call_{int(time.time())}_{random.randint(1000, 9999)}"
    call_sessions[sid] = {"user": req.user_name, "lang": req.language, "started": time.time(), "turns": 0}
    user_memory["calls"] = user_memory.get("calls", 0) + 1
    save_json(USER_PATH, user_memory)
    return {
        "session_id": sid,
        "message": f"Hafa {req.user_name}! Call started. I dey listen... Talk to me.",
        "face": {"mouth": 0.2, "eyes": "open", "face": "smile"},
    }


@app.post("/api/voice/teach")
def teach(req: TeachRequest):
    teach_word(req.word, req.pronunciation)
    return {"success": True, "word": req.word.strip().lower(), "memory_entries": len(pronunciation_memory)}


@app.post("/api/learn/example")
def learn_example(req: LearnExampleRequest):
    for k, v in req.pattern.items():
        AMERICAN_MELT_SYSTEM[k.lower()] = v.lower()
        PIDGIN_SYSTEM[k.lower()] = v.lower()
    return {
        "success": True,
        "lesson": req.lesson,
        "message": "Learned PATTERN from example, not copy person.",
        "total_patterns": len(AMERICAN_MELT_SYSTEM) + len(PIDGIN_SYSTEM),
    }


@app.get("/api/voice/status")
def status():
    return {
        "ready": True,
        "engine": "CELESTRA v11 CUMULATIVE v4->v11",
        "progress": "v4 25% -> v5 35% -> v6 40% -> v7 45% -> v8.1 60% -> v8.2 70% -> v8.3 78% -> v9 82% -> v10 85% -> v11 88-90%",
        "mode": "CPU ONLY - OWN VOICE - UNLIMITED - NO Copy Person - EXAMPLES = TEACHERS",
        "identity": voice_profile["identity"],
        "whatsapp_configured": WHATSAPP_TOKEN != "YOUR_WHATSAPP_TOKEN_HERE",
        "memory_entries": len(pronunciation_memory),
        "talks": user_memory.get("talks", 0),
        "calls": user_memory.get("calls", 0),
        "active_calls": len(call_sessions),
        "cores": {c.value: c.tasks_done for c in cores.values()},
        "human_percent": "88-90% - Cumulative",
        "lessons": brain.lessons,
        "status": "ready - v11 CUMULATIVE",
    }


@app.websocket("/ws/call")
async def websocket_call(ws: WebSocket):
    await ws.accept()
    session_id = f"ws_{int(time.time())}"
    call_sessions[session_id] = {"started": time.time(), "turns": 0}
    try:
        await ws.send_json(
            {
                "type": "connected",
                "session_id": session_id,
                "message": "Hafa Boss! Call connected. I dey listen live... v4 to v11 all inside me.",
                "latency": latency_tracker.snapshot(),
            }
        )
        while True:
            data = await ws.receive_json()
            if data.get("type") == "start":
                await ws.send_json({"type": "started", "message": f"Hafa {data.get('user_name', 'Boss')}! Call live."})
                continue
            if data.get("type") == "end":
                await ws.send_json({"type": "ended", "message": "Okay o, call ended. I go miss you."})
                break
            user_text = data.get("text", "")
            emotion = data.get("emotion", "warm")
            laughter = data.get("laughter", False)
            t0 = time.perf_counter()
            state = brain.think(user_text, emotion, laughter)
            reply = brain.generate_reply(user_text, state)
            llm_ms = (time.perf_counter() - t0) * 1000.0
            t1 = time.perf_counter()
            wav = voice_engine.synthesize(reply, state.emotion, state.language, state.should_laugh or laughter, state)
            tts_ms = (time.perf_counter() - t1) * 1000.0
            snap = latency_tracker.record(stt_ms=data.get("stt_ms"), llm_ms=llm_ms, tts_ms=tts_ms)
            call_sessions[session_id]["turns"] += 1
            await ws.send_json(
                {
                    "type": "reply",
                    "reply": reply,
                    "language": state.language,
                    "intent": state.intent,
                    "emotion": state.emotion.value,
                    "face_emotion": state.face_emotion,
                    "audio_base64": base64.b64encode(wav).decode("utf-8"),
                    "face_frames": getattr(voice_engine, "last_face_frames", []),
                    "face_duration": getattr(voice_engine, "last_duration", 0),
                    "turn": call_sessions[session_id]["turns"],
                    "latency": snap,
                }
            )
    except WebSocketDisconnect:
        pass
    finally:
        if session_id in call_sessions:
            del call_sessions[session_id]


if __name__ == "__main__":
    import uvicorn

    print("=== CELESTRA v11 CUMULATIVE v4->v11 STARTING ===")
    print("Open: http://localhost:8000 - Talking Head + Wave Visualizer")
    uvicorn.run(app, host="0.0.0.0", port=8000)
