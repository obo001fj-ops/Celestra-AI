# ============================================================
# CELESTRA v14 - ETERNAL INTELLIGENCE
# Unified AI | Adaptive Memory | Multi-Brain | Self-Healing
# Voice Integration | Evolution Laboratory | FastAPI
# Python 3.10+
#
# IMPORTANT:
# AI models require configured API credentials.
# Voice uses configured STT/TTS endpoints OR self-hosted v11 CPU voice fallback.
# Learning uses feedback and stored performance data.
# The system never silently rewrites its own source code.
# ============================================================

import asyncio
import base64
import importlib
import json
import logging
import os
import re
import sqlite3
import statistics
import threading
import time
import uuid
from contextlib import asynccontextmanager
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Dict, List, Optional
from urllib.parse import urlparse

from celestra_voice_engine.celestra_v11_core import (
    brain as v11_brain,
    pronunciation_memory,
    teach_word,
    voice_engine as v11_voice_engine,
    voice_profile,
)

# ============================================================
# 1. CONFIGURATION
# ============================================================

APP_NAME = "CELESTRA"
VERSION = "14.0 ETERNAL"

REQUEST_TIMEOUT = int(os.getenv("CELESTRA_TIMEOUT", "35"))
MAX_PARALLEL_MODELS = int(os.getenv("CELESTRA_MAX_MODELS", "5"))
MAX_UPLOAD_BYTES = 25 * 1024 * 1024

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s | CELESTRA | %(levelname)s | %(message)s",
)
log = logging.getLogger("CELESTRA")


def utc_now() -> str:
    return datetime.now(timezone.utc).isoformat()


def get_default_data_dir() -> Path:
    data_dir = Path(os.getenv("CELESTRA_DATA", os.getenv("CELESTRA_DATA_DIR", "./celestra_data")))
    data_dir.mkdir(parents=True, exist_ok=True)
    return data_dir


def _is_http_url(url: str) -> bool:
    if not url:
        return False
    parsed = urlparse(url.strip())
    return parsed.scheme in ("http", "https") and bool(parsed.netloc)


def _get_requests():
    return importlib.import_module("requests")


class CelestraServiceError(RuntimeError):
    """Domain error mapped cleanly to HTTP status codes inside FastAPI."""

    def __init__(self, status_code: int, detail: str):
        super().__init__(detail)
        self.status_code = status_code
        self.detail = detail


# ============================================================
# 2. DATABASE ENGINE
# ============================================================


class EternalDatabase:
    def __init__(self, path: str | Path):
        self.path = str(path)
        if self.path != ":memory:":
            Path(self.path).parent.mkdir(parents=True, exist_ok=True)
        self.initialize()

    def connect(self) -> sqlite3.Connection:
        conn = sqlite3.connect(
            self.path,
            timeout=20,
            check_same_thread=False,
        )
        conn.row_factory = sqlite3.Row
        return conn

    def initialize(self) -> None:
        with self.connect() as db:
            if self.path != ":memory:":
                db.execute("PRAGMA journal_mode=WAL")

            db.execute(
                """
                CREATE TABLE IF NOT EXISTS conversations (
                    id TEXT PRIMARY KEY,
                    user_id TEXT,
                    question TEXT,
                    answer TEXT,
                    created_at TEXT
                )
                """
            )

            db.execute(
                """
                CREATE TABLE IF NOT EXISTS memories (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    user_id TEXT,
                    content TEXT,
                    category TEXT,
                    importance REAL DEFAULT 0.5,
                    created_at TEXT
                )
                """
            )

            db.execute(
                """
                CREATE TABLE IF NOT EXISTS feedback (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    conversation_id TEXT,
                    score REAL,
                    comment TEXT,
                    created_at TEXT
                )
                """
            )

            db.execute(
                """
                CREATE TABLE IF NOT EXISTS lessons (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    lesson TEXT UNIQUE,
                    confidence REAL DEFAULT 0.5,
                    repetitions INTEGER DEFAULT 1,
                    updated_at TEXT
                )
                """
            )

            db.execute(
                """
                CREATE TABLE IF NOT EXISTS evolution (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    experiment TEXT,
                    result REAL,
                    details TEXT,
                    created_at TEXT
                )
                """
            )

            db.execute(
                """
                CREATE INDEX IF NOT EXISTS memory_user_index
                ON memories(user_id)
                """
            )

    def save_conversation(self, user_id: str, question: str, answer: str) -> str:
        conversation_id = str(uuid.uuid4())
        with self.connect() as db:
            db.execute(
                """
                INSERT INTO conversations (id, user_id, question, answer, created_at)
                VALUES (?, ?, ?, ?, ?)
                """,
                (
                    conversation_id,
                    user_id[:100],
                    question[:12000],
                    answer[:24000],
                    utc_now(),
                ),
            )
        return conversation_id

    def save_memory(
        self,
        user_id: str,
        content: str,
        category: str = "general",
        importance: float = 0.5,
    ) -> None:
        clean_content = (content or "").strip()
        if not clean_content or len(clean_content) > 3000:
            return

        clamped_importance = max(0.0, min(1.0, float(importance)))
        with self.connect() as db:
            db.execute(
                """
                INSERT INTO memories
                (user_id, content, category, importance, created_at)
                VALUES (?, ?, ?, ?, ?)
                """,
                (
                    (user_id or "default")[:100],
                    clean_content,
                    (category or "general")[:80],
                    clamped_importance,
                    utc_now(),
                ),
            )

    def get_memories(self, user_id: str, limit: int = 15) -> List[Dict[str, Any]]:
        safe_limit = max(1, min(100, int(limit)))
        with self.connect() as db:
            rows = db.execute(
                """
                SELECT content, category, importance
                FROM memories
                WHERE user_id = ?
                ORDER BY importance DESC, id DESC
                LIMIT ?
                """,
                ((user_id or "default")[:100], safe_limit),
            ).fetchall()
        return [dict(row) for row in rows]

    def delete_memories(self, user_id: str) -> int:
        with self.connect() as db:
            cur = db.execute(
                "DELETE FROM memories WHERE user_id = ?",
                ((user_id or "default")[:100],),
            )
            return int(cur.rowcount or 0)

    def add_feedback(self, conversation_id: str, score: float, comment: str) -> None:
        with self.connect() as db:
            db.execute(
                """
                INSERT INTO feedback
                (conversation_id, score, comment, created_at)
                VALUES (?, ?, ?, ?)
                """,
                (
                    (conversation_id or "")[:120],
                    float(score),
                    (comment or "")[:2000],
                    utc_now(),
                ),
            )

    def learn_lesson(self, lesson: str, confidence: float = 0.6) -> None:
        clean_lesson = (lesson or "").strip()[:1000]
        if not clean_lesson:
            return

        clamped_confidence = max(0.0, min(1.0, float(confidence)))
        with self.connect() as db:
            db.execute(
                """
                INSERT INTO lessons
                (lesson, confidence, repetitions, updated_at)
                VALUES (?, ?, 1, ?)
                ON CONFLICT(lesson) DO UPDATE SET
                confidence = MIN(1.0, confidence + 0.05),
                repetitions = repetitions + 1,
                updated_at = excluded.updated_at
                """,
                (clean_lesson, clamped_confidence, utc_now()),
            )

    def get_lessons(self, limit: int = 20) -> List[Dict[str, Any]]:
        safe_limit = max(1, min(100, int(limit)))
        with self.connect() as db:
            rows = db.execute(
                """
                SELECT lesson, confidence, repetitions
                FROM lessons
                ORDER BY confidence DESC, repetitions DESC
                LIMIT ?
                """,
                (safe_limit,),
            ).fetchall()
        return [dict(row) for row in rows]

    def record_experiment(self, name: str, result: float, details: Any) -> None:
        clamped_result = max(0.0, min(1.0, float(result)))
        with self.connect() as db:
            db.execute(
                """
                INSERT INTO evolution
                (experiment, result, details, created_at)
                VALUES (?, ?, ?, ?)
                """,
                (
                    (name or "unnamed")[:160],
                    clamped_result,
                    json.dumps(details if details is not None else {}),
                    utc_now(),
                ),
            )

    def statistics(self) -> Dict[str, int]:
        with self.connect() as db:
            return {
                "conversations": db.execute("SELECT COUNT(*) FROM conversations").fetchone()[0],
                "memories": db.execute("SELECT COUNT(*) FROM memories").fetchone()[0],
                "feedback_entries": db.execute("SELECT COUNT(*) FROM feedback").fetchone()[0],
                "learned_lessons": db.execute("SELECT COUNT(*) FROM lessons").fetchone()[0],
                "experiments": db.execute("SELECT COUNT(*) FROM evolution").fetchone()[0],
            }


# ============================================================
# 3. MULTI-BRAIN CONFIGURATION
# ============================================================


def load_providers() -> List[Dict[str, str]]:
    raw = os.getenv("CELESTRA_PROVIDERS", "")
    if raw:
        try:
            configs = json.loads(raw)
            providers: List[Dict[str, str]] = []
            for item in configs:
                if not isinstance(item, dict):
                    continue
                env_var = str(item.get("api_key_env", "")).strip()
                api_key = os.getenv(env_var, item.get("api_key", "")) if env_var else item.get("api_key", "")
                base_url = str(item.get("base_url", "")).strip().rstrip("/")
                model = str(item.get("model", "")).strip()
                if not _is_http_url(base_url) or not model:
                    continue
                providers.append(
                    {
                        "name": str(item.get("name", "AI"))[:80],
                        "base_url": base_url,
                        "api_key": str(api_key or ""),
                        "model": model,
                    }
                )
            return providers
        except Exception as exc:
            log.error("Provider configuration error: %s", exc)

    key = os.getenv("OPENAI_API_KEY")
    if key:
        base_url = os.getenv("OPENAI_BASE_URL", "https://api.openai.com/v1").strip().rstrip("/")
        if _is_http_url(base_url):
            return [
                {
                    "name": "Primary Brain",
                    "base_url": base_url,
                    "api_key": key,
                    "model": os.getenv("OPENAI_MODEL", "gpt-4o-mini"),
                }
            ]

    return []


# ============================================================
# 4. ETERNAL MEMORY INTELLIGENCE
# ============================================================


class EternalMemory:
    def __init__(self, database: EternalDatabase):
        self.db = database

    def remember(self, user_id: str, text: str, category: str = "general") -> None:
        self.db.save_memory(
            user_id,
            text,
            category,
            importance=0.7,
        )

    def recall(self, user_id: str) -> str:
        memories = self.db.get_memories(user_id)
        return "\n".join(f"- {item['content']}" for item in memories)

    def lessons(self) -> List[Dict[str, Any]]:
        return self.db.get_lessons()


# ============================================================
# 5. AI BRAIN ENGINE
# ============================================================


class AIBrain:
    def __init__(self, providers: Optional[List[Dict[str, str]]] = None):
        self._semaphore: Optional[asyncio.Semaphore] = None
        self._providers = providers

    @property
    def providers(self) -> List[Dict[str, str]]:
        return load_providers() if self._providers is None else self._providers

    def _get_semaphore(self) -> asyncio.Semaphore:
        if self._semaphore is None:
            self._semaphore = asyncio.Semaphore(max(1, MAX_PARALLEL_MODELS))
        return self._semaphore

    def request_model(self, provider: Dict[str, str], messages: List[Dict[str, str]]) -> str:
        requests_mod = _get_requests()
        headers = {"Content-Type": "application/json"}
        if provider.get("api_key"):
            headers["Authorization"] = "Bearer " + provider["api_key"]

        payload = {
            "model": provider["model"],
            "messages": messages,
            "temperature": 0.65,
        }

        response = requests_mod.post(
            provider["base_url"] + "/chat/completions",
            headers=headers,
            json=payload,
            timeout=REQUEST_TIMEOUT,
        )
        response.raise_for_status()
        data = response.json()
        return data["choices"][0]["message"]["content"]

    async def think(self, provider: Dict[str, str], messages: List[Dict[str, str]]) -> Dict[str, Any]:
        async with self._get_semaphore():
            for attempt in range(3):
                try:
                    start = time.time()
                    answer = await asyncio.to_thread(
                        self.request_model,
                        provider,
                        messages,
                    )
                    return {
                        "name": provider["name"],
                        "answer": answer,
                        "latency": round(time.time() - start, 2),
                        "success": True,
                    }
                except Exception as exc:
                    log.warning(
                        "%s attempt %s failed: %s",
                        provider["name"],
                        attempt + 1,
                        exc,
                    )
                    if attempt < 2:
                        await asyncio.sleep(0.5 * (attempt + 1))

            return {
                "name": provider["name"],
                "answer": "",
                "latency": 0,
                "success": False,
            }

    async def process(self, messages: List[Dict[str, str]]) -> List[Dict[str, Any]]:
        active_providers = self.providers
        if not active_providers:
            raise CelestraServiceError(
                status_code=503,
                detail="No AI provider configured. Add an API key.",
            )

        tasks = [self.think(provider, messages) for provider in active_providers]
        return await asyncio.gather(*tasks)


# ============================================================
# 6. INTELLIGENT RESPONSE SYNTHESIS
# ============================================================


class ResponseSynthesizer:
    @staticmethod
    def similarity(first: str, second: str) -> float:
        a = set(re.findall(r"\w+", (first or "").lower()))
        b = set(re.findall(r"\w+", (second or "").lower()))
        if not a or not b:
            return 0.0
        return len(a & b) / max(1, len(a | b))

    @staticmethod
    def confidence(results: List[Dict[str, Any]]) -> float:
        successful = [result for result in results if result.get("success")]
        if not successful:
            return 0.0
        if len(successful) == 1:
            return 0.5

        similarities = []
        for i in range(len(successful)):
            for j in range(i + 1, len(successful)):
                similarities.append(
                    ResponseSynthesizer.similarity(
                        successful[i]["answer"],
                        successful[j]["answer"],
                    )
                )
        return round(statistics.mean(similarities), 3) if similarities else 0.5

    @staticmethod
    def build_prompt(results: List[Dict[str, Any]]) -> str:
        successful = [item for item in results if item.get("success")]
        evidence = [
            f"MODEL: {item['name']}\nRESPONSE:\n{item['answer'][:6000]}"
            for item in successful
        ]
        return (
            """
You are CELESTRA's final reasoning and synthesis engine.

Analyze the supplied AI responses.

Instructions:
1. Identify shared conclusions.
2. Identify disagreements.
3. Detect unsupported assumptions.
4. Do not invent evidence or sources.
5. Correct obvious reasoning errors.
6. Preserve important uncertainty.
7. Produce one coherent, natural answer.
8. Do not expose internal orchestration details.
9. If evidence is insufficient, say so.
10. Answer the user's actual question.

MODEL RESPONSES:

"""
            + "\n\n".join(evidence)
        )


# ============================================================
# 7. CELESTRA PERSONALITY AND REASONING
# ============================================================

SYSTEM_PROMPT = """
You are CELESTRA, an advanced conversational AI assistant.

PERSONALITY:
- Natural, intelligent and composed.
- Helpful without unnecessary repetition.
- Conversational rather than robotic.
- Clear and direct.
- Honest about uncertainty.
- Adapt your communication to the user's needs.

INTELLIGENCE:
- Reason carefully before answering.
- Distinguish facts from assumptions.
- Never fabricate research or verification.
- Explain complicated concepts clearly.
- Maintain conversation context.
- Respect user preferences and corrections.

VOICE:
- Use natural spoken-language phrasing.
- Avoid unnecessary headings when preparing speech.
- Use punctuation to support natural speech rhythm.

IDENTITY:
You are CELESTRA.
""".strip()


# ============================================================
# 8. ETERNAL SELF-IMPROVEMENT ENGINE
# ============================================================


class EternalEvolution:
    def __init__(self, database: EternalDatabase):
        self.db = database
        self.version = VERSION

    def evaluate(self, answer: str) -> float:
        text = (answer or "").strip()
        score = 0.0
        if len(text) > 30:
            score += 0.25
        if len(text) > 100:
            score += 0.20
        if not text.startswith("I cannot"):
            score += 0.10
        if not re.search(r"(undefined|traceback|internal server error)", text, re.I):
            score += 0.20
        if text:
            score += 0.25
        return min(1.0, round(score, 4))

    def learn_from_feedback(self, score: int, comment: str) -> None:
        clean_comment = (comment or "").strip()
        if score >= 4:
            lesson = (
                "Maintain response approach: " + clean_comment
                if clean_comment
                else "Maintain clear, helpful response approach."
            )
            self.db.learn_lesson(lesson, 0.65)
        elif score <= 2:
            lesson = (
                "Improve response approach: " + clean_comment
                if clean_comment
                else "Improve directness and accuracy of response."
            )
            self.db.learn_lesson(lesson, 0.7)

    def propose_improvement(self) -> Dict[str, Any]:
        lessons = self.db.get_lessons()
        return {
            "version": self.version,
            "learned_lessons": lessons,
            "automatic_code_changes": False,
            "message": (
                "Improvements are recorded and evaluated. "
                "Source changes require testing and approval."
            ),
        }

    def record_experiment(self, name: str, result: float, details: Any) -> None:
        self.db.record_experiment(name, result, details)

    def status(self) -> Dict[str, Any]:
        return {
            "engine": "ETERNAL",
            "version": self.version,
            "database": "connected",
            "statistics": self.db.statistics(),
        }


# ============================================================
# 9. LATENCY TRACKER + MAIN CELESTRA INTELLIGENCE
# ============================================================


class PipelineLatencyTracker:
    def __init__(self):
        self._lock = threading.Lock()
        self.stt_ms: Optional[float] = None
        self.llm_ms: Optional[float] = None
        self.tts_ms: Optional[float] = None
        self.engine: str = "celestra-v14-eternal"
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


class CelestraIntelligence:
    def __init__(
        self,
        db: EternalDatabase,
        brain: Optional[AIBrain] = None,
        memory: Optional[EternalMemory] = None,
        synthesizer: Optional[ResponseSynthesizer] = None,
        evolution: Optional[EternalEvolution] = None,
        latency_tracker: Optional[PipelineLatencyTracker] = None,
    ):
        self.db = db
        self.brain = brain or AIBrain()
        self.memory = memory or EternalMemory(db)
        self.synthesizer = synthesizer or ResponseSynthesizer()
        self.evolution = evolution or EternalEvolution(db)
        self.latency_tracker = latency_tracker or PipelineLatencyTracker()

    async def chat(
        self,
        question: str,
        user_id: str = "default",
        history: Optional[List[Dict[str, Any]]] = None,
    ) -> Dict[str, Any]:
        if not (question or "").strip():
            raise CelestraServiceError(
                status_code=400,
                detail="Question cannot be empty.",
            )

        t_llm0 = time.perf_counter()
        history = history or []
        memories = self.memory.recall(user_id)
        lessons = self.memory.lessons()
        lesson_text = "\n".join(item["lesson"] for item in lessons[:10])

        system = (
            SYSTEM_PROMPT
            + "\n\nRELEVANT USER MEMORY:\n"
            + memories
            + "\n\nLEARNED RESPONSE GUIDANCE:\n"
            + lesson_text
        )

        messages: List[Dict[str, str]] = [{"role": "system", "content": system}]

        for item in history[-12:]:
            if not isinstance(item, dict):
                continue
            role = item.get("role")
            if role not in ("user", "assistant"):
                continue
            content = str(item.get("content", ""))[:5000]
            if content:
                messages.append({"role": role, "content": content})

        messages.append({"role": "user", "content": question})

        results = await self.brain.process(messages)
        successful = [result for result in results if result.get("success")]

        if not successful:
            raise CelestraServiceError(
                status_code=502,
                detail="All configured AI providers failed.",
            )

        agreement = self.synthesizer.confidence(results)

        if len(successful) == 1:
            final_answer = successful[0]["answer"]
        else:
            synthesis_messages = [
                {"role": "system", "content": SYSTEM_PROMPT},
                {
                    "role": "user",
                    "content": (
                        self.synthesizer.build_prompt(results)
                        + "\n\nORIGINAL QUESTION:\n"
                        + question
                    ),
                },
            ]
            synthesizer_provider = next(
                (p for p in self.brain.providers if p["name"] == successful[0]["name"]),
                self.brain.providers[0],
            )
            try:
                final_answer = await asyncio.to_thread(
                    self.brain.request_model,
                    synthesizer_provider,
                    synthesis_messages,
                )
            except Exception as exc:
                log.warning("Synthesis failed: %s", exc)
                final_answer = successful[0]["answer"]

        llm_elapsed_ms = (time.perf_counter() - t_llm0) * 1000.0
        self.latency_tracker.record(llm_ms=llm_elapsed_ms, engine="celestra-v14-multi-brain")

        conversation_id = self.db.save_conversation(user_id, question, final_answer)
        score = self.evolution.evaluate(final_answer)

        return {
            "id": conversation_id,
            "answer": final_answer,
            "quality_score": score,
            "model_count": len(successful),
            "model_failures": len(results) - len(successful),
            "agreement_indicator": agreement,
            "latency_seconds": round(sum(float(x.get("latency", 0)) for x in successful), 2),
            "version": VERSION,
        }


# ============================================================
# 10. VOICE ENGINE (EXTERNAL STT/TTS + v11 CPU SELF-HOSTED FALLBACK)
# ============================================================


class VoiceEngine:
    def __init__(
        self,
        stt_url: Optional[str] = None,
        tts_url: Optional[str] = None,
        api_key: Optional[str] = None,
        latency_tracker: Optional[PipelineLatencyTracker] = None,
    ):
        self.stt_url = (stt_url if stt_url is not None else os.getenv("CELESTRA_STT_URL", "")).strip()
        self.tts_url = (tts_url if tts_url is not None else os.getenv("CELESTRA_TTS_URL", "")).strip()
        self.api_key = (api_key if api_key is not None else os.getenv("CELESTRA_VOICE_API_KEY", "")).strip()
        self.latency_tracker = latency_tracker

    def headers(self) -> Dict[str, str]:
        result: Dict[str, str] = {}
        if self.api_key:
            result["Authorization"] = "Bearer " + self.api_key
        return result

    async def transcribe(self, audio_bytes: bytes, filename: str = "audio.wav") -> str:
        if not self.stt_url or not _is_http_url(self.stt_url):
            raise CelestraServiceError(
                status_code=503,
                detail="Configure CELESTRA_STT_URL first.",
            )

        safe_name = re.sub(r"[^A-Za-z0-9._-]", "_", Path(filename or "audio.wav").name) or "audio.wav"
        t0 = time.perf_counter()

        def perform() -> str:
            requests_mod = _get_requests()
            response = requests_mod.post(
                self.stt_url,
                headers=self.headers(),
                files={"file": (safe_name, audio_bytes, "application/octet-stream")},
                data={"model": os.getenv("CELESTRA_STT_MODEL", "whisper-1")},
                timeout=90,
            )
            response.raise_for_status()
            return response.json()["text"]

        try:
            text = await asyncio.to_thread(perform)
            if self.latency_tracker is not None:
                self.latency_tracker.record(stt_ms=(time.perf_counter() - t0) * 1000.0)
            return text
        except CelestraServiceError:
            raise
        except Exception as exc:
            log.error("STT failure: %s", exc)
            raise CelestraServiceError(
                status_code=502,
                detail="Speech recognition failed.",
            )

    async def speak(
        self,
        text: str,
        *,
        emotion: str = "warm",
        language: str = "auto",
        bcp47_tag: Optional[str] = None,
        rhythm: Optional[str] = None,
        speed: float = 1.0,
        laughter: bool = False,
        allow_local_fallback: bool = True,
    ) -> Dict[str, Any]:
        t0 = time.perf_counter()
        if self.tts_url and _is_http_url(self.tts_url):
            def perform() -> bytes:
                requests_mod = _get_requests()
                response = requests_mod.post(
                    self.tts_url,
                    headers=self.headers(),
                    json={
                        "model": os.getenv("CELESTRA_TTS_MODEL", "kokoro"),
                        "voice": os.getenv("CELESTRA_VOICE", "af_heart"),
                        "input": text,
                        "response_format": "mp3",
                    },
                    timeout=90,
                )
                response.raise_for_status()
                return response.content

            try:
                audio = await asyncio.to_thread(perform)
                tts_ms = (time.perf_counter() - t0) * 1000.0
                if self.latency_tracker is not None:
                    self.latency_tracker.record(tts_ms=tts_ms, engine="celestra-v14-tts")
                return {
                    "audio": audio,
                    "media_type": "audio/mpeg",
                    "language": language,
                    "rhythm": rhythm or "expressive_natural",
                    "engine": "celestra-v14-tts",
                    "tts_ms": round(tts_ms, 1),
                }
            except Exception as exc:
                log.error("TTS failure: %s", exc)
                raise CelestraServiceError(
                    status_code=502,
                    detail="Voice generation failed.",
                )

        if not allow_local_fallback:
            raise CelestraServiceError(
                status_code=503,
                detail="Configure CELESTRA_TTS_URL first.",
            )

        def perform_local() -> Dict[str, Any]:
            state = v11_brain.think(
                text,
                emotion_str=emotion,
                laughter=laughter,
                language_hint=bcp47_tag or language,
                rhythm_hint=rhythm,
            )
            wav = v11_voice_engine.synthesize(
                text,
                state.emotion,
                state.language,
                laughter,
                state,
                speed_override=speed,
            )
            return {
                "audio": wav,
                "media_type": "audio/wav",
                "language": state.language,
                "rhythm": state.rhythm,
                "engine": "celestra-v14-cpu-fallback",
            }

        result = await asyncio.to_thread(perform_local)
        tts_ms = (time.perf_counter() - t0) * 1000.0
        result["tts_ms"] = round(tts_ms, 1)
        if self.latency_tracker is not None:
            self.latency_tracker.record(tts_ms=tts_ms, engine=result["engine"])
        return result


# ============================================================
# 11. BROWSER UI (/ui) WITH WAVE VISUALIZER & LATENCY OVERLAY
# ============================================================

V14_HTML = """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>CELESTRA v14 - ETERNAL INTELLIGENCE</title>
  <style>
    * { box-sizing: border-box; }
    body {
      margin: 0;
      min-height: 100vh;
      background: #070b14;
      color: #f8fafc;
      font-family: system-ui, -apple-system, sans-serif;
      display: flex;
      flex-direction: column;
      align-items: center;
      padding: 20px;
      position: relative;
      overflow-x: hidden;
    }
    #waveBgCanvas {
      position: fixed;
      inset: 0;
      width: 100vw;
      height: 100vh;
      z-index: 0;
      pointer-events: none;
    }
    #latencyOverlay {
      position: fixed;
      top: 14px;
      right: 14px;
      z-index: 20;
      background: rgba(15, 23, 42, 0.88);
      border: 1px solid rgba(56, 189, 248, 0.35);
      border-radius: 14px;
      padding: 10px 14px;
      min-width: 220px;
      font-size: 12px;
    }
    .latency-title { display: flex; justify-content: space-between; align-items: center; font-weight: 700; color: #7dd3fc; margin-bottom: 6px; }
    .latency-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; }
    .latency-pill { background: rgba(30, 41, 59, 0.85); border-radius: 8px; padding: 6px 8px; text-align: center; }
    .latency-label { font-size: 10px; color: #94a3b8; font-weight: 700; }
    .latency-val { font-size: 13px; font-weight: 700; margin-top: 2px; font-variant-numeric: tabular-nums; }
    .dot { display: inline-block; width: 8px; height: 8px; border-radius: 50%; background: #22c55e; }
    .dot.fair { background: #f59e0b; }
    .dot.slow { background: #ef4444; }
    .shell { position: relative; z-index: 1; max-width: 640px; width: 100%; margin-top: 40px; }
    .card { background: rgba(15, 23, 42, 0.82); border: 1px solid rgba(148, 163, 184, 0.2); border-radius: 16px; padding: 18px; }
    textarea { width: 100%; min-height: 76px; border-radius: 10px; border: 1px solid #334155; background: #0f172a; color: #f8fafc; padding: 10px; }
    .row { display: flex; gap: 10px; margin-top: 10px; flex-wrap: wrap; }
    button { background: #0284c7; color: #fff; border: none; border-radius: 10px; padding: 10px 14px; font-weight: 600; cursor: pointer; }
    button.alt { background: #7c3aed; }
    #chatLog { margin-top: 14px; display: flex; flex-direction: column; gap: 10px; }
    .msg { background: rgba(30, 41, 59, 0.72); border-radius: 10px; padding: 10px 12px; white-space: pre-wrap; }
  </style>
</head>
<body>
  <canvas id="waveBgCanvas"></canvas>
  <div id="latencyOverlay">
    <div class="latency-title">
      <span>CELESTRA v14 Latency</span>
      <span><span id="latencyHealthDot" class="dot"></span> <span id="latencyStatusLabel">Optimal</span></span>
    </div>
    <div class="latency-grid">
      <div class="latency-pill"><div class="latency-label">STT</div><div id="sttLatencyVal" class="latency-val">-- ms</div></div>
      <div class="latency-pill"><div class="latency-label">LLM</div><div id="llmLatencyVal" class="latency-val">-- ms</div></div>
      <div class="latency-pill"><div class="latency-label">TTS</div><div id="ttsLatencyVal" class="latency-val">-- ms</div></div>
    </div>
  </div>
  <div class="shell">
    <h1>CELESTRA v14 ETERNAL</h1>
    <div class="card">
      <textarea id="questionBox" placeholder="Ask CELESTRA anything..."></textarea>
      <div class="row">
        <button id="askBtn" type="button">Ask Eternal Brain</button>
        <button id="micBtn" class="alt" type="button">Toggle Mic Wave</button>
      </div>
      <div id="chatLog"></div>
    </div>
  </div>
  <script>
    const canvas = document.getElementById("waveBgCanvas");
    const ctx = canvas.getContext("2d");
    let audioCtx = null, analyser = null, micSource = null, micStream = null;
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

    async function toggleMicWave() {
      if (isListening) {
        isListening = false;
        if (micSource) { try { micSource.disconnect(); } catch (_) {} micSource = null; }
        if (micStream) { micStream.getTracks().forEach((t) => t.stop()); micStream = null; }
        if (audioCtx && audioCtx.state !== "closed") { audioCtx.close().catch(() => {}); audioCtx = null; }
        analyser = null;
        return;
      }
      micStream = await navigator.mediaDevices.getUserMedia({ audio: true });
      const AudioCtx = window.AudioContext || window.webkitAudioContext;
      audioCtx = new AudioCtx();
      if (audioCtx.state === "suspended") await audioCtx.resume();
      analyser = audioCtx.createAnalyser();
      analyser.fftSize = 256;
      micSource = audioCtx.createMediaStreamSource(micStream);
      micSource.connect(analyser);
      timeData = new Uint8Array(analyser.fftSize);
      freqData = new Uint8Array(analyser.frequencyBinCount);
      isListening = true;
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
      if (isListening && (nowMs - lastRipple > 360 - smoothed * 180)) {
        lastRipple = nowMs;
        ripples.push({ r: 64, a: Math.min(0.65, 0.2 + smoothed * 0.55), s: 2 + smoothed * 4, lw: 1.5 + smoothed * 2.5 });
      }
      const maxR = Math.hypot(cx, cy) * 1.1;
      for (let i = ripples.length - 1; i >= 0; i--) {
        const rp = ripples[i]; rp.r += rp.s; rp.a *= 0.985;
        if (rp.r > maxR || rp.a < 0.015) { ripples.splice(i, 1); continue; }
        ctx.beginPath();
        for (let p = 0; p <= 72; p++) {
          const th = (p / 72) * Math.PI * 2;
          const rr = rp.r + Math.sin(th * 5 + phase) * (4 + smoothed * 16);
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

    function appendMessage(label, text) {
      const card = document.createElement("div");
      card.className = "msg";
      const strong = document.createElement("strong");
      strong.textContent = label + ": ";
      const body = document.createElement("span");
      body.textContent = text;
      card.appendChild(strong);
      card.appendChild(body);
      document.getElementById("chatLog").appendChild(card);
    }

    document.getElementById("micBtn").addEventListener("click", () => { toggleMicWave().catch(() => {}); });
    document.getElementById("askBtn").addEventListener("click", async () => {
      const q = document.getElementById("questionBox").value.trim();
      if (!q) return;
      appendMessage("You", q);
      const res = await fetch("/api/chat", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ question: q, user_id: "default" })
      });
      const data = await res.json();
      appendMessage("CELESTRA", data.answer || data.detail || "No response");
      pollLatencyMetrics();
    });
  </script>
</body>
</html>
"""


# ============================================================
# 12. FASTAPI APPLICATION FACTORY
# ============================================================


def create_v14_app(db_path: Optional[str | Path] = None):
    from fastapi import FastAPI, File, HTTPException, Request, UploadFile
    from fastapi.responses import HTMLResponse, JSONResponse, Response
    from pydantic import BaseModel, Field

    resolved_db_path = db_path or (get_default_data_dir() / "eternal_memory.db")
    db = EternalDatabase(resolved_db_path)
    latency_tracker = PipelineLatencyTracker()
    brain = AIBrain()
    memory = EternalMemory(db)
    synthesizer = ResponseSynthesizer()
    evolution = EternalEvolution(db)
    celestra = CelestraIntelligence(
        db=db,
        brain=brain,
        memory=memory,
        synthesizer=synthesizer,
        evolution=evolution,
        latency_tracker=latency_tracker,
    )
    voice = VoiceEngine(latency_tracker=latency_tracker)

    class ChatRequest(BaseModel):
        question: str = Field(min_length=1, max_length=12000)
        user_id: str = Field(default="default", max_length=100)
        history: list = Field(default_factory=list)

    class FeedbackRequest(BaseModel):
        conversation_id: str = Field(min_length=1, max_length=120)
        score: int = Field(ge=1, le=5)
        comment: str = Field(default="", max_length=2000)

    class MemoryRequest(BaseModel):
        user_id: str = Field(default="default", max_length=100)
        content: str = Field(min_length=1, max_length=3000)
        category: str = Field(default="general", max_length=80)

    class ExperimentRequest(BaseModel):
        name: str = Field(min_length=1, max_length=160)
        result: float = Field(ge=0, le=1)
        details: dict = Field(default_factory=dict)

    class SpeakRequest(BaseModel):
        text: str = Field(min_length=1, max_length=10000)
        emotion: str = "warm"
        language: str = "auto"
        bcp47_tag: Optional[str] = None
        rhythm: Optional[str] = None
        speed: float = 1.0
        laughter: bool = False

    class TeachRequest(BaseModel):
        word: str = Field(min_length=1, max_length=120)
        pronunciation: str = Field(min_length=1, max_length=240)

    @asynccontextmanager
    async def lifespan(_app: FastAPI):
        log.info("=" * 55)
        log.info("CELESTRA v14 ETERNAL STARTING")
        log.info("Persistent memory initialized: %s", db.path)
        log.info("Evolution laboratory initialized")
        log.info("AI providers configured: %s", len(brain.providers))
        log.info("Voice STT configured: %s", bool(voice.stt_url))
        log.info("Voice TTS configured: %s", bool(voice.tts_url))
        log.info("ETERNAL INTELLIGENCE ONLINE")
        log.info("=" * 55)
        yield

    app = FastAPI(
        title="CELESTRA ETERNAL",
        description="CELESTRA v14 Intelligent AI System",
        version=VERSION,
        lifespan=lifespan,
    )

    @app.exception_handler(CelestraServiceError)
    async def handle_service_error(_request: Request, exc: CelestraServiceError):
        return JSONResponse(status_code=exc.status_code, content={"detail": exc.detail})

    @app.get("/")
    async def home(request: Request):
        accept = request.headers.get("accept", "")
        if "text/html" in accept and "application/json" not in accept:
            return HTMLResponse(V14_HTML)
        return {
            "name": APP_NAME,
            "version": VERSION,
            "status": "online",
            "intelligence": "ETERNAL",
        }

    @app.get("/ui", response_class=HTMLResponse)
    async def ui_page():
        return V14_HTML

    @app.get("/health")
    async def health():
        return {
            "status": "healthy",
            "database": db.statistics(),
            "providers_configured": len(brain.providers),
            "voice_stt": bool(voice.stt_url),
            "voice_tts": bool(voice.tts_url) or True,
            "external_voice_tts": bool(voice.tts_url),
            "timestamp": utc_now(),
        }

    @app.post("/api/chat")
    async def chat(request: ChatRequest):
        return await celestra.chat(
            request.question,
            request.user_id,
            request.history,
        )

    @app.post("/api/feedback")
    async def feedback(request: FeedbackRequest):
        db.add_feedback(
            request.conversation_id,
            request.score,
            request.comment,
        )
        evolution.learn_from_feedback(
            request.score,
            request.comment,
        )
        return {
            "success": True,
            "message": "Feedback stored for future improvement.",
        }

    @app.post("/api/memory")
    async def create_memory(request: MemoryRequest):
        memory.remember(
            request.user_id,
            request.content,
            request.category,
        )
        return {
            "success": True,
            "message": "Memory stored.",
        }

    @app.get("/api/memory/{user_id}")
    async def get_memory(user_id: str):
        return {"memories": db.get_memories(user_id)}

    @app.delete("/api/memory/{user_id}")
    async def delete_memory(user_id: str):
        deleted = db.delete_memories(user_id)
        return {
            "success": True,
            "deleted": deleted,
            "message": "User memories deleted.",
        }

    @app.post("/api/voice/transcribe")
    async def transcribe_audio(file: UploadFile = File(...)):
        audio = await file.read()
        if not audio or len(audio) > MAX_UPLOAD_BYTES:
            raise HTTPException(
                status_code=400,
                detail="Invalid or oversized audio file.",
            )
        text = await voice.transcribe(audio, file.filename or "audio.wav")
        return {"text": text}

    @app.post("/api/voice/speak")
    async def speak_text(request: SpeakRequest):
        spoken = await voice.speak(
            request.text,
            emotion=request.emotion,
            language=request.language,
            bcp47_tag=request.bcp47_tag,
            rhythm=request.rhythm,
            speed=request.speed,
            laughter=request.laughter,
            allow_local_fallback=True,
        )
        snap = latency_tracker.snapshot()
        return Response(
            content=spoken["audio"],
            media_type=spoken["media_type"],
            headers={
                "X-Celestra-Lang": str(spoken["language"]),
                "X-Celestra-Rhythm": str(spoken["rhythm"]),
                "X-Celestra-Engine": str(spoken["engine"]),
                "X-Celestra-Stt-Ms": str(snap.get("stt_ms") or 0),
                "X-Celestra-Llm-Ms": str(snap.get("llm_ms") or 0),
                "X-Celestra-Tts-Ms": str(spoken.get("tts_ms") or snap.get("tts_ms") or 0),
            },
        )

    @app.post("/api/voice/chat")
    async def voice_chat(file: UploadFile = File(...), user_id: str = "default"):
        audio = await file.read()
        if not audio or len(audio) > MAX_UPLOAD_BYTES:
            raise HTTPException(
                status_code=400,
                detail="Invalid or oversized audio.",
            )
        question = await voice.transcribe(audio, file.filename or "audio.wav")
        result = await celestra.chat(question, user_id)
        spoken = await voice.speak(result["answer"], allow_local_fallback=True)
        return {
            "question": question,
            "answer": result["answer"],
            "conversation_id": result["id"],
            "audio_base64": base64.b64encode(spoken["audio"]).decode("ascii"),
            "mime_type": spoken["media_type"],
            "latency": latency_tracker.snapshot(),
        }

    @app.post("/api/voice/teach")
    async def voice_teach(request: TeachRequest):
        teach_word(request.word, request.pronunciation)
        return {
            "success": True,
            "word": request.word.strip().lower(),
            "memory_entries": len(pronunciation_memory),
        }

    @app.get("/api/voice/status")
    async def voice_status():
        return {
            "ready": True,
            "engine": "CELESTRA v14 ETERNAL",
            "mode": "External STT/TTS + v11 CPU Fallback",
            "identity": voice_profile["identity"],
            "memory_entries": len(pronunciation_memory),
            "active_calls": 0,
            "latency": latency_tracker.snapshot(),
        }

    @app.get("/api/metrics/latency")
    async def get_latency_metrics():
        return latency_tracker.snapshot()

    @app.get("/api/evolution/status")
    async def evolution_status():
        return evolution.status()

    @app.get("/api/evolution/proposals")
    async def evolution_proposals():
        return evolution.propose_improvement()

    @app.post("/api/evolution/experiment")
    async def evolution_experiment(request: ExperimentRequest):
        evolution.record_experiment(
            request.name,
            request.result,
            request.details,
        )
        return {
            "success": True,
            "experiment": request.name,
            "recorded_result": request.result,
            "message": "Experiment recorded.",
        }

    @app.get("/api/system")
    async def system_status():
        providers = brain.providers
        return {
            "name": APP_NAME,
            "version": VERSION,
            "providers": [provider["name"] for provider in providers],
            "provider_count": len(providers),
            "memory_database": db.statistics(),
            "voice": {
                "stt_available": bool(voice.stt_url),
                "tts_available": bool(voice.tts_url) or True,
                "external_tts_configured": bool(voice.tts_url),
            },
            "evolution": "active",
            "automatic_source_rewriting": False,
        }

    return app


app = None
try:
    import fastapi as _fastapi_check  # noqa: F401
    import pydantic as _pydantic_check  # noqa: F401
    app = create_v14_app()
except ImportError:
    _fastapi_check = None


if __name__ == "__main__":
    import uvicorn

    asgi_app = app or create_v14_app()
    uvicorn.run(
        asgi_app,
        host=os.getenv("HOST", "0.0.0.0"),
        port=int(os.getenv("PORT", "8000")),
        workers=1,
    )
