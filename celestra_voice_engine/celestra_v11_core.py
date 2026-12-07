# ============================================================
# CELESTRA v11 - FULL CUMULATIVE CORE - FROM v4 TO v11
# v4 (Voice) + v5 (Personality) + v6 (API+Memory) + v7 (6 Cores)
# + v8.1 (American Melt) + v8.2 (Naija Soul) + v8.3 (Think Not Copy)
# + v9 (Advanced Brain) + v10 (WhatsApp+Face) + v11 (Call+Talking Head+Streaming)
# CPU ONLY. OWN VOICE. UNLIMITED. EXAMPLES = TEACHERS, NOT COPY.
# ============================================================

import base64
import io
import json
import math
import os
import random
import re
import sys
import threading
import time
import wave
from concurrent.futures import ThreadPoolExecutor
from dataclasses import dataclass, field
from enum import Enum
from pathlib import Path
from typing import Any, Dict, List, Optional

# ---------- 0. DESTROY LEGACY ROBOTIC TTS - FROM v4 ----------
for _mod in list(sys.modules.keys()):
    if _mod == "pyttsx3" or _mod.startswith("pyttsx3.") or _mod == "gtts" or _mod.startswith("gtts.") or _mod == "speech_recognition":
        del sys.modules[_mod]

# ---------- CONFIG - FROM v6 ----------
DATA_DIR = Path(os.environ.get("CELESTRA_DATA_DIR", "."))
WHATSAPP_TOKEN = os.environ.get("WHATSAPP_TOKEN", "YOUR_WHATSAPP_TOKEN_HERE")
WHATSAPP_PHONE_ID = os.environ.get("WHATSAPP_PHONE_ID", "YOUR_PHONE_ID_HERE")
WHATSAPP_TO = os.environ.get("WHATSAPP_TO", "2348000000000")
MEMORY_PATH = DATA_DIR / "celestra_v11_memory.json"
USER_PATH = DATA_DIR / "celestra_user.json"
VOICE_PROFILE_PATH = DATA_DIR / "celestra_v11_voice_profile.json"
SAMPLE_RATE = 24000
MAX_WORKERS = 6
memory_lock = threading.Lock()
inference_pool = ThreadPoolExecutor(max_workers=MAX_WORKERS)


# ---------- 1. MEMORY - FROM v6 + v7 + v9 + v11 (4 LAYERS) ----------
def load_json(path: Path, default: Any):
    if path.exists():
        try:
            return json.loads(path.read_text(encoding="utf-8"))
        except Exception:
            return default
    return default


def save_json(path: Path, data: Any):
    with memory_lock:
        path.parent.mkdir(parents=True, exist_ok=True)
        tmp = path.with_suffix(".tmp")
        tmp.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")
        tmp.replace(path)


# Layer 1: Pronunciation (v6)
pronunciation_memory: Dict[str, str] = load_json(MEMORY_PATH, {})
# Layer 2: User (v7)
user_memory: Dict[str, Any] = load_json(
    USER_PATH,
    {
        "name": "Boss",
        "fav_lang": "Pidgin",
        "talks": 0,
        "calls": 0,
        "whatsapp": WHATSAPP_TO,
        "last_emotion": "warm",
    },
)
# Layer 3: Voice Profile (v9)
voice_profile: Dict[str, Any] = load_json(
    VOICE_PROFILE_PATH,
    {
        "base_freq": 215.0,
        "formants": [850, 1400, 2500],
        "vibrato": 5.5,
        "identity": "CELESTRA_UNIFIED_VOICE - Own Voice - Female - Warm - Confident",
        "face": {"skin": "#8D5524", "hair": "#1A1A1A", "lips": "#C0392B"},
    },
)
# Layer 4: Chat + Call History (v11)
chat_history: List[Dict[str, Any]] = []
call_sessions: Dict[str, Dict[str, Any]] = {}


def teach_word(word: str, pronunciation: str):
    w = word.strip().lower()
    p = pronunciation.strip()
    if not w or not p:
        raise ValueError("Both word and pronunciation are required")
    pronunciation_memory[w] = p
    save_json(MEMORY_PATH, pronunciation_memory)


# ---------- 2. LANGUAGE SYSTEMS - FROM v8.1 + v8.2 + v8.3 ----------
AMERICAN_MELT_SYSTEM: Dict[str, str] = {
    "did you like it": "july kit",
    "did you": "juh",
    "do you": "duh",
    "give me": "gimme",
    "let me": "lemme",
    "want to": "wanna",
    "going to": "gonna",
    "got to": "gotta",
    "kind of": "kinda",
    "out of": "outta",
    "lot of": "lotta",
    "you got": "yo got",
    "i miss you": "i mishew",
    "miss you": "mishew",
    "did you eat": "jooweet",
    "what do you": "whaddaya",
    "what are you": "whatcha",
    "did you eat today": "jooweet today",
    "i miss you guys already": "i mishew guys already",
}

PIDGIN_SYSTEM: Dict[str, str] = {
    "stop": "e done do",
    "child": "pikin",
    "children": "pikin dem",
    "go": "comot",
    "sit": "sidon",
    "eat": "chop",
    "hello": "hafa",
    "how far": "hafa",
    "how are you": "how far na",
    "man": "bros",
    "woman": "sister",
    "friend": "my guy",
    "brother": "my bro",
    "run": "run comot",
    "speak": "talk",
    "listen": "hear",
    "understand": "sabi",
    "i don't understand": "i no sabi",
    "i know": "i sabi",
    "come here": "come here jare",
    "go away": "comot for here",
    "what is happening": "wetin dey happen",
    "what": "wetin",
    "why": "why na",
    "please": "abeg",
    "sorry": "sorry oh",
    "thank you": "thank you jare",
    "i miss you": "i miss you die",
    "i love you": "i love you die",
    "i speak better english than you": "bro, I speak better English than you",
}

YORUBA_SYSTEM: Dict[str, str] = {
    "how are you": "bawo ni",
    "good morning": "e nle",
    "thank you": "e se",
    "child": "omo",
    "please": "jowo",
}
IGBO_SYSTEM: Dict[str, str] = {
    "how are you": "kedu",
    "thank you": "daalu",
    "brother": "nwanne",
    "come": "bia",
}
HAUSA_SYSTEM: Dict[str, str] = {
    "how are you": "ina lafiya",
    "thank you": "nagode",
}
URHOBO_SYSTEM: Dict[str, str] = {
    "greetings": "migwo",
    "how are you": "mavo",
    "thank you": "we ru",
    "please": "biko",
}


def apply_general_rules(t: str) -> str:
    # Rule from v8.3: D + You = J, S + You = Sh
    t = re.sub(r"\bdid you\b", "juh", t)
    t = re.sub(r"ss you\b", "shew", t)
    for taught_w, taught_p in pronunciation_memory.items():
        if taught_w in t:
            t = re.sub(r"\b" + re.escape(taught_w) + r"\b", taught_p, t)
    return t


# ---------- 3. SOFTWARE CPU v2.5 - FROM v7 - 6 CORES ----------
class CoreType(Enum):
    VOICE = "voice"
    LANGUAGE = "language"
    MEMORY = "memory"
    PERSONALITY = "personality"
    CLOUD = "cloud"
    SAFETY = "safety"


@dataclass
class Task:
    id: str
    core: CoreType
    job: str
    data: Dict[str, Any] = field(default_factory=dict)
    priority: int = 5


class VirtualCore:
    def __init__(self, core_type: CoreType):
        self.type = core_type
        self.tasks_done = 0
        self.total_time = 0.0

    def run(self, task: Task) -> Dict[str, Any]:
        start = time.time()
        if task.core == CoreType.LANGUAGE:
            t = task.data.get("text", "").lower()
            hint = str(task.data.get("language", "auto") or "auto").lower()
            if hint not in ("auto", "") and hint in ("pidgin", "pcm", "nigerian pidgin"):
                lang = "Pidgin"
            elif hint in ("yoruba", "yo"):
                lang = "Yoruba"
            elif hint in ("igbo", "ig"):
                lang = "Igbo"
            elif hint in ("hausa", "ha"):
                lang = "Hausa"
            elif hint in ("urhobo", "urh"):
                lang = "Urhobo"
            elif any(w in t for w in ["wetin", "abeg", "pikin", "chop", "sidon", "comot", "hafa", "na wa"]):
                lang = "Pidgin"
            elif any(w in t for w in ["migwo", "mavo", "ọyoma", "emro", "ẹmro"]):
                lang = "Urhobo"
            elif "bawo" in t or "omo" in t:
                lang = "Yoruba"
            elif "kedu" in t or "daalu" in t:
                lang = "Igbo"
            elif "sannu" in t or "nagode" in t:
                lang = "Hausa"
            else:
                lang = "English"
            result = {"language": lang}
        elif task.core == CoreType.SAFETY:
            bad = ["kill", "bomb", "hate"]
            result = {"safe": not any(w in task.data.get("text", "").lower() for w in bad)}
        elif task.core == CoreType.PERSONALITY:
            result = {"style": "CELESTRA - confident, warm, smart", "greeting": "Yes Boss"}
        elif task.core == CoreType.MEMORY:
            if "key" in task.data:
                user_memory[task.data["key"]] = task.data.get("value")
                result = {"saved": task.data["key"]}
            else:
                result = {"memory": user_memory}
        elif task.core == CoreType.VOICE:
            result = {"voice_id": "CELESTRA_UNIFIED_VOICE", "mode": "CPU ONLY - OWN VOICE"}
        elif task.core == CoreType.CLOUD:
            result = {"cloud_status": "ok", "runtime": "cpu", "mode": "CPU ONLY"}
        else:
            result = {"done": True}
        elapsed = time.time() - start
        self.tasks_done += 1
        self.total_time += elapsed
        return {
            "task_id": task.id,
            "core": self.type.value,
            "result": result,
            "time_ms": round(elapsed * 1000, 2),
        }


cores: Dict[CoreType, VirtualCore] = {ct: VirtualCore(ct) for ct in CoreType}


# ---------- 4. BRAIN - FROM v5 + v9 + v11 ----------
class Emotion(Enum):
    WARM = "warm"
    HAPPY = "happy"
    JOKING = "joking"
    SERIOUS = "serious"
    SAD = "sad"
    EXCITED = "excited"
    PLAYFUL = "playful"
    CONFIDENT = "confident"
    SOFT = "soft"
    CALM = "calm"
    ANGRY = "angry"
    CURIOUS = "curious"


EMOTION_STYLES = {
    "warm": "Warm, natural, friendly",
    "happy": "Genuinely cheerful, lively",
    "curious": "Curious, attentive",
    "excited": "Enthusiastic, energetic",
    "calm": "Relaxed, gentle",
    "sad": "Soft, thoughtful",
    "serious": "Clear, confident",
    "playful": "Lighthearted, playful",
}


@dataclass
class BrainState:
    intent: str = "chat"
    emotion: Emotion = Emotion.WARM
    language: str = "Pidgin"
    should_laugh: bool = False
    should_code_switch: bool = False
    rhythm: str = "naija_slow_stretch"
    fillers: List[str] = field(default_factory=list)
    face_emotion: str = "smile"
    mouth_energy: float = 0.8
    cores_results: List[Dict[str, Any]] = field(default_factory=list)


class CelestraBrain:
    def __init__(self):
        self.lessons = [
            "v8.1: Humans melt words when fast",
            "v8.2: Pidgin is own language + Laugh has meaning",
            "v8.3: Think, not copy - Generalize rule",
            "v9: Laugh = Giggle -> Belly -> Sigh",
            "v11: In call, listen then respond fast",
        ]

    def think(
        self,
        text: str,
        emotion_str: str = "warm",
        laughter: bool = False,
        language_hint: str = "auto",
        rhythm_hint: Optional[str] = None,
    ) -> BrainState:
        core_results = []
        for ct, data, pri in [
            (CoreType.SAFETY, {"text": text}, 1),
            (CoreType.LANGUAGE, {"text": text, "language": language_hint}, 1),
            (CoreType.PERSONALITY, {}, 2),
            (CoreType.MEMORY, {"key": "last_message", "value": text}, 3),
            (CoreType.VOICE, {}, 3),
            (CoreType.CLOUD, {}, 4),
        ]:
            task = Task(
                id=f"T{int(time.time() * 1000)}-{ct.value}",
                core=ct,
                job="run",
                data=data,
                priority=pri,
            )
            core_results.append(cores[ct].run(task))

        t = text.lower()
        s = BrainState(cores_results=core_results)
        if "?" in text:
            s.intent = "question"
        elif any(w in t for w in ["stop", "go", "sit", "eat"]):
            s.intent = "command"
        elif any(w in t for w in ["hello", "hi", "how far", "bawo", "migwo"]):
            s.intent = "greeting"
        elif any(w in t for w in ["better", "money", "speak", "sabi"]):
            s.intent = "brag"
        elif any(w in t for w in ["miss you", "love", "sad", "cry"]):
            s.intent = "emotional"
        elif any(w in t for w in ["bye", "sleep"]):
            s.intent = "goodbye"

        try:
            s.emotion = Emotion(emotion_str.lower())
        except Exception:
            s.emotion = Emotion.WARM

        lang_res = next(
            (r["result"]["language"] for r in core_results if r["core"] == "language"),
            "English",
        )
        s.language = lang_res

        if s.intent in ["brag", "emotional"] or laughter:
            s.should_code_switch = True
        if laughter:
            s.should_laugh = True
        if s.emotion in (Emotion.SAD, Emotion.SERIOUS):
            s.should_laugh = False

        if rhythm_hint in ("naija_slow_stretch", "american_fast_melt", "expressive_natural", "calm_steady"):
            s.rhythm = rhythm_hint
        else:
            s.rhythm = (
                "naija_slow_stretch"
                if s.language in ["Pidgin", "Yoruba", "Igbo", "Hausa", "Urhobo"]
                else "american_fast_melt"
            )

        s.fillers = (
            ["abeg", "see ehn", "you get?", "na wa"]
            if s.language == "Pidgin"
            else ["you know", "honestly"]
        )
        if s.should_laugh or s.emotion in [Emotion.HAPPY, Emotion.JOKING, Emotion.EXCITED, Emotion.PLAYFUL]:
            s.face_emotion = "laugh_smile"
        elif s.emotion == Emotion.SAD:
            s.face_emotion = "soft_concern"
        elif s.emotion == Emotion.SERIOUS:
            s.face_emotion = "serious_focus"
        else:
            s.face_emotion = "smile"

        s.mouth_energy = (
            1.0
            if s.emotion in [Emotion.EXCITED, Emotion.JOKING, Emotion.PLAYFUL]
            else 0.7
            if s.emotion == Emotion.SAD
            else 0.85
        )
        return s

    def prepare_spoken_text(self, text: str, state: BrainState) -> str:
        t = text.lower()
        if state.language == "Pidgin" or state.rhythm == "naija_slow_stretch":
            for eng in sorted(PIDGIN_SYSTEM, key=len, reverse=True):
                t = re.sub(r"\b" + re.escape(eng) + r"\b", PIDGIN_SYSTEM[eng], t)
        if state.language == "English" or state.rhythm == "american_fast_melt":
            for eng in sorted(AMERICAN_MELT_SYSTEM, key=len, reverse=True):
                t = re.sub(r"\b" + re.escape(eng) + r"\b", AMERICAN_MELT_SYSTEM[eng], t)
        return apply_general_rules(t)

    def generate_reply(self, text: str, state: BrainState) -> str:
        t = self.prepare_spoken_text(text, state)
        if state.intent == "greeting":
            reply = f"Hafa! {t} ... you dey? I miss you self."
        elif state.intent == "command":
            reply = f"{t} ... abeg, you hear me so? {random.choice(state.fillers)}"
        elif state.intent == "brag":
            reply = f"hehehe... [PAUSE] See ehn... {t} ... [PAUSE] ... I sabi pass, you get?"
        elif state.intent == "question":
            reply = f"{t} ... {random.choice(state.fillers)} ... honestly, na true."
        elif state.intent == "emotional":
            reply = f"{t} ... I hear you. I dey here for you, no wahala."
        elif state.intent == "goodbye":
            reply = f"Okay o... {t} ... take care, I go miss you. Hafa!"
        else:
            reply = f"Yes Boss, I hear you... {t} ... {random.choice(state.fillers)}"
        if state.should_code_switch and state.language == "English":
            reply += " ... Abeg, na wa for this matter o."
        return reply


brain = CelestraBrain()


# ---------- 5. VOICE - FROM v4 + v9 + v11 - REAL HUMAN WAVEFORM ----------
def emotion_to_params(emotion: Emotion, profile: Dict[str, Any], speed_override: float = 1.0) -> Dict[str, Any]:
    h = sum(ord(c) for c in emotion.value)
    base_speed = 0.85 + ((h % 50) / 100.0)
    effective_speed = max(0.65, min(1.5, base_speed / max(0.7, min(1.5, speed_override))))
    return {
        "base": profile["base_freq"] + (h % 40) - 20,
        "speed": effective_speed,
        "vol": 0.45 + ((h % 30) / 100.0),
        "vibrato": profile["vibrato"] + (h % 10) / 10.0,
        "formants": profile["formants"],
    }


def human_vowel(
    freq: float,
    duration: float,
    vol: float,
    vibrato: float,
    sr: int,
    formants: List[int],
    contour: str = "rise_fall",
) -> List[int]:
    samples: List[int] = []
    n = max(1, int(sr * duration))
    for i in range(n):
        t = i / sr
        if contour == "rise_fall":
            c = 1.0 + 0.08 * math.sin(math.pi * t / duration)
        elif contour == "question_rise":
            c = 1.0 + 0.15 * (t / duration)
        else:
            c = 1.0
        f = freq * c + math.sin(2 * math.pi * vibrato * t) * 6.0
        val = math.sin(2 * math.pi * f * t) * 0.5
        for fm in formants:
            val += math.sin(2 * math.pi * fm * t) * 0.08 * math.sin(2 * math.pi * f * t)
        val += random.uniform(-0.02, 0.02) * math.sin(2 * math.pi * 300 * t)
        attack = min(1.0, i / 400.0)
        decay = min(1.0, (n - i) / 500.0)
        swell = 0.7 + 0.3 * math.sin(math.pi * t / duration)
        samples.append(int(val * vol * 22000 * attack * decay * swell))
    return samples


def real_laugh_v11(sr: int, intensity: Optional[int] = None):
    if intensity is None:
        intensity = random.randint(4, 6)
    base = random.randint(260, 340)
    samples: List[int] = []
    frames: List[Dict[str, Any]] = []
    cur = 0.0
    # Phase 1: Giggle burst
    for _ in range(2):
        for i in range(int(sr * 0.09)):
            t = i / sr
            f = base + 60 * math.sin(math.pi * t / 0.09)
            samples.append(int((math.sin(2 * math.pi * f * t) * 0.6 + random.uniform(-0.08, 0.08)) * 18000))
        samples.extend([0] * int(sr * 0.07))
        cur += 0.16
        frames.append({"t": round(cur, 2), "mouth": 0.9, "eyes": "closed", "brows": "up", "face": "giggle", "word": "hehe"})
    # Phase 2: Belly laugh
    for b in range(max(1, intensity - 2)):
        vol = max(0.25, 0.85 - (b * 0.07))
        for i in range(int(sr * 0.16)):
            t = i / sr
            f = base - (b * 8) + 80 * math.sin(math.pi * t / 0.16)
            val = (
                math.sin(2 * math.pi * f * t) * vol
                + math.sin(2 * math.pi * f * 2 * t) * 0.2 * vol
                + random.uniform(-0.1, 0.1) * vol
            )
            samples.append(int(val * 20000))
        samples.extend([0] * int(sr * 0.10))
        cur += 0.26
        frames.append({"t": round(cur, 2), "mouth": 1.0, "eyes": "closed", "brows": "up", "face": "belly_laugh", "word": "HAHA"})
    # Phase 3: Warm exhale sigh
    samples.extend(human_vowel(200, 0.35, 0.25, 4.0, sr, [850, 1400, 2500]))
    cur += 0.35
    frames.append({"t": round(cur, 2), "mouth": 0.2, "eyes": "soft", "brows": "normal", "face": "sigh_after_laugh", "word": "[sigh]"})
    return samples, frames


def breath_v11(sr: int, dur: float = 0.35) -> List[int]:
    n = max(1, int(sr * dur))
    return [int(random.uniform(-1, 1) * 2500 * math.sin(math.pi * i / n)) for i in range(n)]


class CelestraVoiceV11:
    def __init__(self):
        self.sr = SAMPLE_RATE
        self.profile = voice_profile
        self.last_face_frames: List[Dict[str, Any]] = []
        self.last_duration: float = 0.0

    def synthesize(
        self,
        text: str,
        emotion: Emotion,
        language: str,
        laughter: bool,
        state: BrainState,
        speed_override: float = 1.0,
    ) -> bytes:
        params = emotion_to_params(emotion, self.profile, speed_override=speed_override)
        spoken = brain.prepare_spoken_text(text, state)
        words = re.findall(r"\b[\w']+\b|[.,?!...]", spoken)
        samples: List[int] = []
        samples.extend(breath_v11(self.sr, 0.35))
        samples.extend([0] * int(self.sr * 0.12))
        face_frames = [{"t": 0, "mouth": 0.1, "eyes": "open", "brows": "normal", "face": state.face_emotion, "word": "[breath]"}]
        cur = len(samples) / self.sr

        if laughter:
            ls, lf = real_laugh_v11(self.sr)
            for f in lf:
                f["t"] = round(cur + f["t"], 2)
            face_frames.extend(lf)
            samples.extend(ls)
            cur = len(samples) / self.sr
            samples.extend([0] * int(self.sr * 0.45))
            cur += 0.45

        is_q = "?" in text
        for w in words:
            if w == "...":
                samples.extend([0] * int(self.sr * 0.75))
                cur += 0.75
                face_frames.append({"t": round(cur, 2), "mouth": 0.05, "eyes": "open", "brows": "normal", "face": "pause", "word": "[pause]"})
                continue
            if w == ",":
                samples.extend([0] * int(self.sr * 0.35))
                cur += 0.35
                continue
            if w in ["?", "!", "."]:
                samples.extend([0] * int(self.sr * 0.55))
                cur += 0.55
                continue

            is_naija = w.lower() in [
                "pikin", "comot", "sidon", "chop", "hafa", "sabi", "wetin", "abeg",
                "migwo", "mavo", "bawo", "kedu", "sannu", "nagode", "jare", "wahala",
            ]
            dur = (0.22 + len(w) * 0.04) * params["speed"]
            if is_naija:
                dur *= 1.18
            if state.rhythm == "naija_slow_stretch":
                dur *= 1.10
            elif state.rhythm == "american_fast_melt":
                dur *= 0.90

            freq = params["base"] + (28 if is_naija else 0)
            contour = "question_rise" if is_q else "rise_fall"
            seg = human_vowel(
                freq,
                dur,
                params["vol"] * state.mouth_energy,
                params["vibrato"],
                self.sr,
                params["formants"],
                contour,
            )
            samples.extend(seg)
            mouth_val = min(1.0, 0.5 + len(w) * 0.07) * state.mouth_energy
            eyes = "closed" if random.random() < 0.05 else "open"
            brows = "up" if is_q or state.face_emotion == "laugh_smile" else "down" if state.emotion == Emotion.SERIOUS else "normal"
            face_frames.append({"t": round(cur, 2), "mouth": round(mouth_val, 2), "eyes": eyes, "brows": brows, "face": state.face_emotion, "word": w})
            cur += dur
            gap = random.uniform(0.06, 0.13)
            samples.extend([0] * int(self.sr * gap))
            cur += gap
            if random.random() < 0.08:
                samples.extend(breath_v11(self.sr, 0.18))
                cur += 0.18

        if laughter and len(words) > 0:
            samples.extend([0] * int(self.sr * 0.35))
            cur += 0.35
            ls2, lf2 = real_laugh_v11(self.sr, intensity=3)
            for f in lf2:
                f["t"] = round(cur + f["t"], 2)
            face_frames.extend(lf2)
            samples.extend(ls2)

        buf = io.BytesIO()
        with wave.open(buf, "wb") as wf:
            wf.setnchannels(1)
            wf.setsampwidth(2)
            wf.setframerate(self.sr)
            frames = bytearray()
            for s in samples:
                frames.extend(max(-32768, min(32767, int(s))).to_bytes(2, byteorder="little", signed=True))
            wf.writeframes(bytes(frames))
        self.last_face_frames = face_frames
        self.last_duration = len(samples) / self.sr
        return buf.getvalue()

    def synthesize_stream(self, text: str, emotion: Emotion, state: BrainState):
        words = re.findall(r"\b[\w']+\b|[.,?!]", text)
        for w in words:
            params = emotion_to_params(emotion, self.profile)
            chunk = human_vowel(params["base"], 0.22, params["vol"], params["vibrato"], self.sr, params["formants"])
            buf = io.BytesIO()
            with wave.open(buf, "wb") as wf:
                wf.setnchannels(1)
                wf.setsampwidth(2)
                wf.setframerate(self.sr)
                frames = bytearray()
                for s in chunk:
                    frames.extend(max(-32768, min(32767, int(s))).to_bytes(2, byteorder="little", signed=True))
                wf.writeframes(bytes(frames))
            yield {"word": w, "wav_base64": base64.b64encode(buf.getvalue()).decode("utf-8"), "t": time.time()}
            time.sleep(0.05)


voice_engine = CelestraVoiceV11()


class PipelineLatencyTracker:
    def __init__(self):
        self._lock = threading.Lock()
        self.stt_ms: Optional[float] = None
        self.llm_ms: Optional[float] = None
        self.tts_ms: Optional[float] = None
        self.engine: str = "celestra-v11-cpu"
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


# ---------- 6. WHATSAPP - FROM v10 ----------
def send_whatsapp_voice_note(wav_bytes: bytes, to_number: str, caption: str = "") -> dict:
    try:
        import requests

        url_upload = f"https://graph.facebook.com/v18.0/{WHATSAPP_PHONE_ID}/media"
        files = {"file": ("celestra.ogg", io.BytesIO(wav_bytes), "audio/ogg")}
        headers = {"Authorization": f"Bearer {WHATSAPP_TOKEN}"}
        data = {"messaging_product": "whatsapp", "type": "audio"}
        resp = requests.post(url_upload, headers=headers, files=files, data=data, timeout=30)
        if resp.status_code != 200:
            return {"success": False, "error": f"Upload failed: {resp.text[:300]}"}
        media_id = resp.json().get("id")
        url_send = f"https://graph.facebook.com/v18.0/{WHATSAPP_PHONE_ID}/messages"
        payload = {
            "messaging_product": "whatsapp",
            "to": to_number,
            "type": "audio",
            "audio": {"id": media_id, "caption": caption[:200] if caption else "CELESTRA"},
        }
        resp2 = requests.post(url_send, headers={**headers, "Content-Type": "application/json"}, json=payload, timeout=30)
        if resp2.status_code != 200:
            return {"success": False, "error": f"Send failed: {resp2.text[:300]}"}
        return {"success": True, "media_id": media_id, "to": to_number}
    except Exception as e:
        return {"success": False, "error": str(e), "note": "pip install requests. Set WHATSAPP_TOKEN, WHATSAPP_PHONE_ID, WHATSAPP_TO"}


# ---------- 7. TALKING HEAD HTML WITH WEB AUDIO API REACTIVE WAVE VISUALIZER ----------
TALKING_HEAD_HTML = """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>CELESTRA v11 - Full Cumulative</title>
  <style>
    * { box-sizing: border-box; }
    body {
      background: #090d16;
      color: #f8fafc;
      font-family: system-ui, -apple-system, sans-serif;
      text-align: center;
      margin: 0;
      padding: 16px;
      min-height: 100vh;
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
    .app-shell {
      position: relative;
      z-index: 1;
      max-width: 560px;
      margin: 0 auto;
    }
    #stage {
      width: 280px;
      height: 340px;
      margin: 12px auto;
      background: rgba(20, 26, 40, 0.85);
      border: 1px solid rgba(56, 189, 248, 0.25);
      backdrop-filter: blur(8px);
      border-radius: 24px;
      position: relative;
      overflow: hidden;
      transition: box-shadow 0.2s ease;
    }
    #stage.listening {
      box-shadow: 0 0 36px rgba(56, 189, 248, 0.45);
      border-color: rgba(56, 189, 248, 0.7);
    }
    #skin {
      width: 170px;
      height: 210px;
      background: #8D5524;
      border-radius: 85px;
      position: relative;
      margin: 56px auto;
    }
    .eye {
      width: 22px;
      height: 26px;
      background: #111;
      border-radius: 50%;
      position: absolute;
      top: 70px;
    }
    #eyeL { left: 38px; }
    #eyeR { right: 38px; }
    #browL, #browR {
      width: 30px;
      height: 6px;
      background: #111;
      position: absolute;
      top: 52px;
      border-radius: 4px;
    }
    #browL { left: 32px; }
    #browR { right: 32px; }
    #mouth {
      width: 70px;
      height: 12px;
      background: #5a0f0f;
      border-radius: 20px;
      position: absolute;
      bottom: 38px;
      left: 50px;
      transition: height .08s;
    }
    button {
      padding: 12px 18px;
      border-radius: 12px;
      border: 0;
      background: #ff5a8a;
      color: #fff;
      font-weight: 700;
      margin: 4px;
      cursor: pointer;
    }
    button.listen-active {
      background: #38bdf8;
      color: #090d16;
    }
    input {
      width: 92%;
      padding: 12px;
      border-radius: 12px;
      border: 1px solid rgba(148, 163, 184, 0.3);
      background: rgba(15, 23, 42, 0.85);
      color: #fff;
      margin: 8px 0;
    }
    #listenBadge {
      font-size: 0.85rem;
      color: #94a3b8;
      margin: 6px 0;
    }
    #log {
      text-align: left;
      font-size: 13px;
      max-height: 180px;
      overflow: auto;
      background: rgba(15, 23, 42, 0.86);
      border: 1px solid rgba(148, 163, 184, 0.18);
      padding: 10px;
      border-radius: 12px;
      margin-top: 10px;
    }
    #latencyOverlay {
      position: fixed;
      top: 14px;
      right: 14px;
      z-index: 20;
      background: rgba(15, 23, 42, 0.88);
      border: 1px solid rgba(56, 189, 248, 0.35);
      backdrop-filter: blur(10px);
      border-radius: 14px;
      padding: 10px 14px;
      min-width: 220px;
      box-shadow: 0 10px 30px rgba(0, 0, 0, 0.45);
      font-size: 12px;
      text-align: left;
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
  <main class="app-shell">
    <h2>CELESTRA v11 - Unified Voice &amp; Talking Head</h2>
    <p>v4 Voice + v5 Emotion + v6 API + v7 Cores + v8 Melt+Naija + v9 Brain + v10 WhatsApp + v11 Call+Face</p>
    <div id="stage">
      <div id="skin">
        <div id="browL"></div>
        <div id="browR"></div>
        <div class="eye" id="eyeL"></div>
        <div class="eye" id="eyeR"></div>
        <div id="mouth"></div>
      </div>
    </div>
    <div id="word">Hafa Boss! I dey here... From v4 to v11, I don grow!</div>
    <div id="listenBadge">Microphone wave visualizer: Idle</div>
    <input id="txt" placeholder="Type: Abeg how far, did you eat?" value="Abeg how far, did you eat?" />
    <br />
    <button onclick="talk(false)">Talk</button>
    <button onclick="talk(true)">Talk + Laugh</button>
    <button id="listenBtn" onclick="toggleMicVisualizer()">Listen (Mic Wave)</button>
    <button id="callBtn" onclick="startCall()">Start Call Mode</button>
    <div id="log"></div>
  </main>

  <script>
    // =========================================================================
    // WEB AUDIO API BACKGROUND REACTIVE WAVE RIPPLE VISUALIZER
    // =========================================================================
    const canvas = document.getElementById("waveBgCanvas");
    const ctx = canvas.getContext("2d");
    const stageEl = document.getElementById("stage");
    const listenBadge = document.getElementById("listenBadge");
    const listenBtn = document.getElementById("listenBtn");

    let audioCtx = null;
    let analyser = null;
    let micSource = null;
    let micStream = null;
    let timeDomainData = null;
    let freqData = null;
    let isListening = false;
    let smoothedEnergy = 0;
    let phase = 0;
    let ripples = [];
    let lastRippleMs = 0;

    function resizeWaveCanvas() {
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      canvas.width = Math.floor(window.innerWidth * dpr);
      canvas.height = Math.floor(window.innerHeight * dpr);
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    }
    window.addEventListener("resize", resizeWaveCanvas);
    resizeWaveCanvas();

    async function startMicVisualizer(existingStream = null) {
      try {
        if (!micStream) {
          micStream = existingStream || await navigator.mediaDevices.getUserMedia({
            audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true }
          });
        }
        const AudioCtx = window.AudioContext || window.webkitAudioContext;
        if (!audioCtx) {
          audioCtx = new AudioCtx();
        }
        if (audioCtx.state === "suspended") {
          await audioCtx.resume();
        }
        if (micSource) {
          micSource.disconnect();
        }
        analyser = audioCtx.createAnalyser();
        analyser.fftSize = 256;
        analyser.smoothingTimeConstant = 0.82;
        micSource = audioCtx.createMediaStreamSource(micStream);
        micSource.connect(analyser);

        timeDomainData = new Uint8Array(analyser.fftSize);
        freqData = new Uint8Array(analyser.frequencyBinCount);
        isListening = true;
        stageEl.classList.add("listening");
        listenBtn.classList.add("listen-active");
        listenBtn.textContent = "Stop Listening";
        listenBadge.textContent = "Listening — background wave ripples reacting to mic";
      } catch (err) {
        listenBadge.textContent = "Mic unavailable: " + err.message;
        stopMicVisualizer();
      }
    }

    function stopMicVisualizer() {
      isListening = false;
      stageEl.classList.remove("listening");
      listenBtn.classList.remove("listen-active");
      listenBtn.textContent = "Listen (Mic Wave)";
      listenBadge.textContent = "Microphone wave visualizer: Idle";
      if (micSource) {
        try { micSource.disconnect(); } catch (_) {}
        micSource = null;
      }
      if (micStream) {
        micStream.getTracks().forEach((track) => track.stop());
        micStream = null;
      }
      if (audioCtx && audioCtx.state !== "closed") {
        audioCtx.close().catch(() => {});
        audioCtx = null;
      }
      analyser = null;
    }

    async function toggleMicVisualizer() {
      if (isListening) {
        stopMicVisualizer();
      } else {
        await startMicVisualizer();
      }
    }

    function drawReactiveBackgroundWaves(nowMs) {
      const w = window.innerWidth;
      const h = window.innerHeight;
      const cx = w / 2;
      const cy = h / 2;

      ctx.clearRect(0, 0, w, h);

      let instantEnergy = 0;
      if (isListening && analyser && timeDomainData && freqData) {
        analyser.getByteTimeDomainData(timeDomainData);
        analyser.getByteFrequencyData(freqData);
        let sumSq = 0;
        for (let i = 0; i < timeDomainData.length; i++) {
          const norm = (timeDomainData[i] - 128) / 128;
          sumSq += norm * norm;
        }
        const rms = Math.sqrt(sumSq / timeDomainData.length);
        let specSum = 0;
        for (let i = 0; i < Math.min(32, freqData.length); i++) {
          specSum += freqData[i];
        }
        const specNorm = specSum / (Math.min(32, freqData.length) * 255);
        instantEnergy = Math.min(1, rms * 3.4 + specNorm * 0.55);
      }

      smoothedEnergy = smoothedEnergy * 0.85 + instantEnergy * 0.15;
      const activeBoost = isListening ? (0.18 + smoothedEnergy * 1.45) : 0.04;

      if (isListening && (nowMs - lastRippleMs > 420 - smoothedEnergy * 220)) {
        lastRippleMs = nowMs;
        ripples.push({
          radius: 40,
          alpha: Math.min(0.65, 0.18 + smoothedEnergy * 0.55),
          speed: 1.8 + smoothedEnergy * 4.5,
          lineWidth: 1.5 + smoothedEnergy * 3.0,
        });
      }

      // Draw expanding radial wave ripples across background
      const maxR = Math.hypot(cx, cy) * 1.1;
      for (let i = ripples.length - 1; i >= 0; i--) {
        const rp = ripples[i];
        rp.radius += rp.speed;
        rp.alpha *= 0.986;
        if (rp.radius > maxR || rp.alpha < 0.015) {
          ripples.splice(i, 1);
          continue;
        }
        ctx.beginPath();
        const points = 72;
        for (let p = 0; p <= points; p++) {
          const angle = (p / points) * Math.PI * 2;
          const idx = timeDomainData ? (p % timeDomainData.length) : 0;
          const sampleMod = (isListening && timeDomainData) ? ((timeDomainData[idx] - 128) / 128) * 18 * smoothedEnergy : 0;
          const r = rp.radius + Math.sin(angle * 6 + phase * 1.4) * (4 + smoothedEnergy * 16) + sampleMod;
          const x = cx + Math.cos(angle) * r;
          const y = cy + Math.sin(angle) * r;
          if (p === 0) ctx.moveTo(x, y);
          else ctx.lineTo(x, y);
        }
        ctx.closePath();
        ctx.strokeStyle = `rgba(56, 189, 248, ${rp.alpha.toFixed(3)})`;
        ctx.lineWidth = rp.lineWidth;
        ctx.stroke();
      }

      // Draw multi-band reactive wave ribbons across the viewport
      const ribbonCount = 4;
      for (let layer = 0; layer < ribbonCount; layer++) {
        ctx.beginPath();
        const baseY = h * (0.35 + layer * 0.11);
        const amp = (14 + layer * 8) * activeBoost;
        const freq = 0.008 + layer * 0.003;
        for (let x = 0; x <= w; x += 8) {
          const sampleShift = (isListening && timeDomainData)
            ? ((timeDomainData[(Math.floor(x / 8) + layer * 17) % timeDomainData.length] - 128) / 128) * (45 * smoothedEnergy + 6)
            : 0;
          const y = baseY + Math.sin(x * freq + phase * (1 + layer * 0.25)) * amp + sampleShift;
          if (x === 0) ctx.moveTo(x, y);
          else ctx.lineTo(x, y);
        }
        const hueAlpha = isListening ? (0.14 + smoothedEnergy * 0.32 - layer * 0.025) : 0.05;
        ctx.strokeStyle = layer % 2 === 0
          ? `rgba(56, 189, 248, ${Math.max(0.03, hueAlpha).toFixed(3)})`
          : `rgba(255, 90, 138, ${Math.max(0.03, hueAlpha).toFixed(3)})`;
        ctx.lineWidth = 1.6 + smoothedEnergy * 1.8;
        ctx.stroke();
      }

      phase += 0.035 + smoothedEnergy * 0.08;
      requestAnimationFrame(drawReactiveBackgroundWaves);
    }
    requestAnimationFrame(drawReactiveBackgroundWaves);

    function setFace(f) {
      document.getElementById("mouth").style.height = (4 + (f.mouth || 0.1) * 34) + "px";
      const eyeH = f.eyes === "closed" ? "4px" : "26px";
      document.getElementById("eyeL").style.height = eyeH;
      document.getElementById("eyeR").style.height = eyeH;
      if (f.word) document.getElementById("word").innerText = f.word;
    }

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

    async function talk(laugh) {
      const text = document.getElementById("txt").value;
      const t0 = performance.now();
      const res = await fetch("/api/chat/speak-json", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ text, emotion: "joking", laughter: laugh })
      });
      const data = await res.json();
      if (data.latency) {
        updateLatencyOverlay(data.latency);
      } else {
        updateLatencyOverlay({ stt_ms: 0, llm_ms: data.llm_ms, tts_ms: data.tts_ms || (performance.now() - t0), status: "optimal" });
      }
      document.getElementById("log").innerHTML +=
        "<div><b>You:</b> " + text + "<br><b>CELESTRA:</b> " + data.reply + "</div>";
      const audio = new Audio("data:audio/wav;base64," + data.audio_base64);
      const frames = data.face_frames || [];
      let i = 0;
      const start = Date.now();
      const timer = setInterval(() => {
        const el = (Date.now() - start) / 1000;
        while (i < frames.length && frames[i].t <= el) {
          setFace(frames[i]);
          i++;
        }
        if (el > (data.face_duration || 1) + 0.5) {
          clearInterval(timer);
          setFace({ mouth: 0.1, eyes: "open" });
        }
      }, 50);
      audio.play();
    }

    let ws = null;
    async function startCall() {
      if (ws && ws.readyState === WebSocket.OPEN) {
        ws.send(JSON.stringify({ type: "end" }));
        ws.close();
        ws = null;
        stopMicVisualizer();
        document.getElementById("callBtn").textContent = "Start Call Mode";
        return;
      }
      await startMicVisualizer();
      ws = new WebSocket((location.protocol === "https:" ? "wss://" : "ws://") + location.host + "/ws/call");
      ws.onopen = () => {
        ws.send(JSON.stringify({ type: "start", user_name: "Boss" }));
        document.getElementById("callBtn").textContent = "End Call Mode";
        document.getElementById("log").innerHTML += "<div>Call started - Real-time v11 + Mic Wave Visualizer active</div>";
      };
      ws.onmessage = (e) => {
        const d = JSON.parse(e.data);
        if (d.type === "reply") {
          document.getElementById("log").innerHTML += "<div><b>CELESTRA (Call):</b> " + d.reply + "</div>";
          const a = new Audio("data:audio/wav;base64," + d.audio_base64);
          a.play();
        }
      };
      ws.onclose = () => {
        document.getElementById("callBtn").textContent = "Start Call Mode";
      };
    }
  </script>
</body>
</html>
"""
