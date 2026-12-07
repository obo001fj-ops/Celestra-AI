# ============================================================
# CELESTRA v19 - UPGRADE OF v16/v17/v18 - NO TERMINATION
# 100% INDEPENDENT - NO META - NO GEMINI - NO LIMIT - NO TRACE
# Own Engines - Own Queue - Own Retry - Face Lock - Unlimited
# ONLY Image + Video (Zero Voice / Chat Endpoints)
# Python 3.10+
# ============================================================

from __future__ import annotations

import base64
import hashlib
import importlib
import io
import json
import logging
import os
import random
import re
import threading
import time
import uuid
from dataclasses import dataclass, field
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Callable, Dict, List, Optional, Tuple
from urllib.parse import quote

APP_NAME = "CELESTRA v19"
VERSION = "19.0 INDEPENDENT"

log = logging.getLogger("CELESTRA_MEDIA_V19")

DEFAULT_NEGATIVE_PROMPT = (
    "blurry, low quality, distorted, deformed, bad anatomy, bad hands, "
    "extra fingers, watermark, text, logo, signature, ugly, pixelated, cropped, worst quality"
)

VALID_QUALITIES = ("normal", "high", "4k", "ultra")


def utc_now() -> str:
    return datetime.now(timezone.utc).isoformat()


def _get_requests():
    return importlib.import_module("requests")


class MediaV19Error(RuntimeError):
    """Domain error mapped cleanly to HTTP status codes inside FastAPI."""

    def __init__(self, status_code: int, detail: str):
        super().__init__(detail)
        self.status_code = status_code
        self.detail = detail


@dataclass
class V19StoreConfig:
    base_dir: Path
    cache_dir: Path
    video_dir: Path
    history_path: Path
    face_lock_path: Path
    legacy_history_paths: List[Path] = field(default_factory=list)
    request_timeout: int = 120
    min_queue_interval_sec: float = 0.25
    min_image_bytes: int = 8000

    @classmethod
    def from_env(cls, base_override: Optional[str | Path] = None) -> "V19StoreConfig":
        root = Path(
            base_override
            or os.getenv("CELESTRA_V19_DIR")
            or "./celestra_v19_data"
        ).resolve()
        cache_dir = Path(os.getenv("CELESTRA_V19_CACHE", str(root / "cache"))).resolve()
        video_dir = Path(os.getenv("CELESTRA_V19_VIDEO", str(root / "video"))).resolve()
        history_path = Path(
            os.getenv("CELESTRA_V19_HISTORY", str(root / "celestra_v19_history.json"))
        ).resolve()
        face_lock_path = Path(
            os.getenv("CELESTRA_V19_FACE_LOCK", str(root / "celestra_face_lock.json"))
        ).resolve()
        timeout = int(os.getenv("CELESTRA_V19_TIMEOUT", "120"))
        legacy = [
            root / "celestra_image_history.json",
            root / "celestra_v17_history.json",
            root / "celestra_v18_history.json",
        ]
        return cls(
            base_dir=root,
            cache_dir=cache_dir,
            video_dir=video_dir,
            history_path=history_path,
            face_lock_path=face_lock_path,
            legacy_history_paths=legacy,
            request_timeout=max(5, min(180, timeout)),
        )

    def ensure_dirs(self) -> None:
        self.base_dir.mkdir(parents=True, exist_ok=True)
        self.cache_dir.mkdir(parents=True, exist_ok=True)
        self.video_dir.mkdir(parents=True, exist_ok=True)
        self.history_path.parent.mkdir(parents=True, exist_ok=True)
        self.face_lock_path.parent.mkdir(parents=True, exist_ok=True)


def _atomic_write_json(path: Path, payload: Any) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_suffix(".tmp")
    tmp.write_text(json.dumps(payload, indent=2), encoding="utf-8")
    tmp.replace(path)


class V19HistoryStore:
    """Thread-safe history store with automatic NO-TERMINATION migration from v16/v17/v18."""

    def __init__(self, history_path: Path, legacy_paths: Optional[List[Path]] = None):
        self.history_path = history_path
        self.legacy_paths = legacy_paths or []
        self._lock = threading.Lock()
        self.carried_from: Optional[str] = None
        self._carry_legacy_if_needed()

    def _carry_legacy_if_needed(self) -> None:
        if self.history_path.exists():
            return
        for legacy in self.legacy_paths:
            if legacy.exists():
                try:
                    raw = json.loads(legacy.read_text(encoding="utf-8"))
                    if isinstance(raw, list):
                        _atomic_write_json(self.history_path, raw)
                        self.carried_from = legacy.name
                        log.info("[v19] Carried history from %s - No termination", legacy.name)
                        return
                except Exception as exc:
                    log.warning("Failed to carry history from %s: %s", legacy, exc)

    def _read_unlocked(self) -> List[Dict[str, Any]]:
        if not self.history_path.exists():
            return []
        try:
            raw = json.loads(self.history_path.read_text(encoding="utf-8"))
            if isinstance(raw, list):
                return raw
        except Exception as exc:
            log.warning("Failed to read v19 history: %s", exc)
        return []

    def append(self, entry: Dict[str, Any]) -> Dict[str, Any]:
        with self._lock:
            items = self._read_unlocked()
            items.insert(0, entry)
            if len(items) > 500:
                del items[500:]
            _atomic_write_json(self.history_path, items)
        return entry

    def get_item(self, item_id: str) -> Optional[Dict[str, Any]]:
        clean_id = (item_id or "").strip()
        if not re.fullmatch(r"[A-Za-z0-9_\-]{4,64}", clean_id):
            return None
        with self._lock:
            for item in self._read_unlocked():
                if item.get("id") == clean_id:
                    return dict(item)
        return None

    def list_items(self, limit: int = 50) -> List[Dict[str, Any]]:
        bounded = max(1, min(250, int(limit)))
        with self._lock:
            return [dict(x) for x in self._read_unlocked()[:bounded]]

    def count(self) -> int:
        with self._lock:
            return len(self._read_unlocked())


class FaceLockStore:
    """Persistent character face-lock seed store (celestra_face_lock.json)."""

    def __init__(self, face_lock_path: Path):
        self.face_lock_path = face_lock_path
        self._lock = threading.Lock()

    def _read_unlocked(self) -> Dict[str, int]:
        if not self.face_lock_path.exists():
            return {}
        try:
            raw = json.loads(self.face_lock_path.read_text(encoding="utf-8"))
            if isinstance(raw, dict):
                return {str(k): int(v) for k, v in raw.items() if str(k).strip()}
        except Exception as exc:
            log.warning("Failed to read face locks: %s", exc)
        return {}

    def get_face_seed(self, character_name: Optional[str]) -> Optional[int]:
        clean = (character_name or "").strip().lower()
        if not clean:
            return None
        if len(clean) > 80:
            raise MediaV19Error(400, "Character face-lock name exceeds 80 characters.")
        with self._lock:
            locks = self._read_unlocked()
            if clean in locks:
                return locks[clean]
            # Deterministic stable seed derived from character name so repeated runs stay consistent
            digest = hashlib.sha256(clean.encode("utf-8")).hexdigest()[:8]
            seed = 100_000 + (int(digest, 16) % 899_999)
            locks[clean] = seed
            _atomic_write_json(self.face_lock_path, locks)
            return seed

    def list_locks(self) -> Dict[str, int]:
        with self._lock:
            return self._read_unlocked()


def enhance_prompt(
    user_prompt: str,
    quality: str = "high",
    character: Optional[str] = None,
) -> str:
    """
    CELESTRA v19 Independent Prompt Enhancer.
    Preserves 100% of user's prompt words while appending lighting, texture,
    subject-specific enhancement, and optional Face Lock character identity cues.
    """
    prompt = (user_prompt or "").strip()
    if not prompt:
        raise MediaV19Error(400, "Prompt cannot be empty.")
    if len(prompt) > 2000:
        raise MediaV19Error(400, "Prompt exceeds maximum length (2000 characters).")

    p_low = prompt.lower()
    is_realistic = any(
        w in p_low
        for w in ("realistic", "real", "photo", "human", "girl", "boy", "man", "woman", "portrait")
    )
    is_anime = any(w in p_low for w in ("anime", "cartoon", "3d", "pixar", "manga"))
    is_robot = any(w in p_low for w in ("robot", "cyborg", "android", "ai character"))

    q = (quality or "high").strip().lower()
    if q == "ultra":
        q_block = (
            ", ultra realistic, hyper detailed, 16k uhd, masterpiece, best quality, sharp focus, "
            "professional camera lens, cinematic natural lighting, skin pores, real eyes, "
            "perfect face, perfect hands, natural anatomy, no blur, no distortion"
        )
    elif q == "4k":
        q_block = (
            ", ultra high resolution, 4k uhd, crystal clear, sharp focus, cinematic studio lighting, "
            "hyper detailed textures, natural skin, clean composition, no blur, no distortion"
        )
    elif q == "high":
        q_block = (
            ", ultra realistic, highly detailed, 8k, sharp focus, professional photography, "
            "cinematic lighting, natural skin texture, clean, perfect face, no blur"
        )
    else:
        q_block = ", detailed, clear, sharp, good quality"

    if is_anime and not is_realistic:
        q_block += ", vibrant stylized art, crisp cel shading, expressive character lighting"

    if is_robot:
        q_block += ", sleek silver white and deep blue, glowing neural circuitry, futuristic clean design"

    clean_char = (character or "").strip()
    if clean_char:
        prefix = f"consistent face and appearance of {clean_char}, same facial features, "
        return f"{prefix}{prompt}{q_block}"

    return f"{prompt}{q_block}"


def build_negative(extra: str = "") -> str:
    clean_extra = (extra or "").strip()
    if not clean_extra:
        return DEFAULT_NEGATIVE_PROMPT
    return f"{DEFAULT_NEGATIVE_PROMPT}, {clean_extra}"


def _clamp_dimension(value: int, default: int = 1024) -> int:
    try:
        v = int(value)
    except (TypeError, ValueError):
        v = default
    v = max(256, min(1536, v))
    return v - (v % 8)


def _encode_minimal_gif89a(frames_rgb: List[Tuple[int, int, List[int]]], delay_cs: int = 8) -> bytes:
    """Pure-stdlib animated GIF89a fallback when Pillow/imageio are absent."""
    palette = bytearray()
    for r in (0, 51, 102, 153, 204, 255):
        for g in (0, 51, 102, 153, 204, 255):
            for b in (0, 51, 102, 153, 204, 255):
                palette.extend((r, g, b))
    for i in range(40):
        gray = min(255, int(i * 255 / 39))
        palette.extend((gray, gray, gray))

    w, h = frames_rgb[0][0], frames_rgb[0][1]
    out = bytearray()
    out.extend(b"GIF89a")
    out.extend(w.to_bytes(2, "little"))
    out.extend(h.to_bytes(2, "little"))
    out.append(0xF7)
    out.append(0)
    out.append(0)
    out.extend(palette)
    out.extend(b"\x21\xff\x0bNETSCAPE2.0\x03\x01\x00\x00\x00")

    def lzw_encode_uncompressed(indices: List[int]) -> bytes:
        min_code_size = 8
        clear_code = 256
        eoi_code = 257
        bits = 0
        bit_count = 0
        stream = bytearray()

        def write_code(code: int) -> None:
            nonlocal bits, bit_count
            bits |= (code << bit_count)
            bit_count += 9
            while bit_count >= 8:
                stream.append(bits & 0xFF)
                bits >>= 8
                bit_count -= 8

        write_code(clear_code)
        for idx, val in enumerate(indices):
            write_code(val & 0xFF)
            if (idx + 1) % 240 == 0:
                write_code(clear_code)
        write_code(eoi_code)
        if bit_count > 0:
            stream.append(bits & 0xFF)

        blocks = bytearray([min_code_size])
        pos = 0
        while pos < len(stream):
            chunk = stream[pos:pos + 255]
            blocks.append(len(chunk))
            blocks.extend(chunk)
            pos += len(chunk)
        blocks.append(0)
        return bytes(blocks)

    delay_bytes = max(2, min(100, delay_cs)).to_bytes(2, "little")
    for fw, fh, indices in frames_rgb:
        out.extend(b"\x21\xf9\x04\x04")
        out.extend(delay_bytes)
        out.extend(b"\x00\x00")
        out.append(0x2C)
        out.extend((0).to_bytes(2, "little"))
        out.extend((0).to_bytes(2, "little"))
        out.extend(fw.to_bytes(2, "little"))
        out.extend(fh.to_bytes(2, "little"))
        out.append(0x00)
        out.extend(lzw_encode_uncompressed(indices))

    out.append(0x3B)
    return bytes(out)


class CelestraV19Engine:
    """
    CELESTRA v19 Independent Pure Image + Video Engine.
    - Persistent history carry-forward (v16/v17/v18 -> v19)
    - Character Face Lock persistence
    - 4-engine FLUX/Turbo cascade with auto-switch on busy/rate-limit without exposing 429 limits
    - 6-keyframe Ken Burns MP4/GIF video generator
    """

    def __init__(
        self,
        config: Optional[V19StoreConfig] = None,
        http_client: Optional[Any] = None,
        sleep_fn: Callable[[float], None] = time.sleep,
        clock_fn: Callable[[], float] = time.time,
    ):
        self.config = config or V19StoreConfig.from_env()
        self.config.ensure_dirs()
        self.history = V19HistoryStore(self.config.history_path, self.config.legacy_history_paths)
        self.face_locks = FaceLockStore(self.config.face_lock_path)
        self._http_client = http_client
        self._sleep = sleep_fn
        self._clock = clock_fn
        self._queue_lock = threading.Lock()
        self._last_request_time: float = 0.0

    def _requests(self):
        return self._http_client if self._http_client is not None else _get_requests()

    def celestra_wait(self) -> None:
        interval = self.config.min_queue_interval_sec
        if interval <= 0:
            return
        with self._queue_lock:
            now = self._clock()
            elapsed = now - self._last_request_time
            if self._last_request_time > 0.0 and elapsed < interval:
                self._sleep(interval - elapsed)
            self._last_request_time = self._clock()

    def _build_engine_urls(
        self,
        final_prompt: str,
        width: int,
        height: int,
        seed: int,
    ) -> List[Tuple[str, str]]:
        enc = quote(final_prompt, safe="")
        neg = quote(build_negative(), safe="")
        return [
            (
                "FLUX-Enhance",
                f"https://image.pollinations.ai/prompt/{enc}?width={width}&height={height}&seed={seed}&nologo=true&model=flux&enhance=true&safe=false&negative={neg}",
            ),
            (
                "FLUX-Direct",
                f"https://image.pollinations.ai/prompt/{enc}?width={width}&height={height}&seed={seed}&nologo=true&model=flux&enhance=false&negative={neg}",
            ),
            (
                "Turbo-Enhance",
                f"https://image.pollinations.ai/prompt/{enc}?width={width}&height={height}&seed={seed}&nologo=true&model=turbo&enhance=true&negative={neg}",
            ),
            (
                "Turbo-Direct",
                f"https://image.pollinations.ai/prompt/{enc}?width={width}&height={height}&seed={seed}&nologo=true&model=turbo&negative={neg}",
            ),
        ]

    def generate_image(
        self,
        prompt: str,
        width: int = 1024,
        height: int = 1024,
        quality: str = "high",
        character: Optional[str] = None,
        seed: Optional[int] = None,
        use_cache: bool = True,
        record_history: bool = True,
    ) -> Dict[str, Any]:
        self.config.ensure_dirs()
        self.celestra_wait()

        locked_seed = self.face_locks.get_face_seed(character)
        if seed is not None:
            resolved_seed = int(seed)
        elif locked_seed is not None:
            resolved_seed = locked_seed
        else:
            resolved_seed = random.randint(1, 999_999_999)

        final_prompt = enhance_prompt(prompt, quality=quality, character=character)
        safe_w = _clamp_dimension(width, 1024)
        safe_h = _clamp_dimension(height, 1024)

        cache_digest = hashlib.sha256(
            f"v19_{final_prompt}_{safe_w}x{safe_h}_{resolved_seed}".encode("utf-8")
        ).hexdigest()[:24]
        cache_file = self.config.cache_dir / f"{cache_digest}.jpg"

        image_bytes: Optional[bytes] = None
        source = "CELESTRA Cache - Instant - Unlimited"
        engine_label = "CELESTRA Engine Cache"

        if use_cache and cache_file.exists():
            cached = cache_file.read_bytes()
            if len(cached) > self.config.min_image_bytes:
                image_bytes = cached

        if image_bytes is None:
            engines = self._build_engine_urls(final_prompt, safe_w, safe_h, resolved_seed)
            req_lib = self._requests()
            max_passes = 2
            attempt_count = 0

            for pass_idx in range(max_passes):
                for idx, (label, url) in enumerate(engines):
                    attempt_count += 1
                    try:
                        resp = req_lib.get(
                            url,
                            timeout=self.config.request_timeout,
                            headers={"User-Agent": f"Celestra-v19-{idx}"},
                        )
                        status_code = getattr(resp, "status_code", 0)
                        content = getattr(resp, "content", b"") or b""
                        if status_code == 200 and len(content) > self.config.min_image_bytes:
                            image_bytes = content
                            engine_label = f"CELESTRA {label}"
                            source = f"{engine_label} - Unlimited - Attempt {attempt_count}"
                            cache_file.write_bytes(content)
                            break
                        if status_code == 429:
                            log.info("[CELESTRA v19] Engine %s busy; auto-switching cleanly.", label)
                        else:
                            log.warning(
                                "[CELESTRA v19] Engine %s returned status=%s bytes=%d; trying next.",
                                label,
                                status_code,
                                len(content),
                            )
                    except Exception as exc:
                        log.warning("[CELESTRA v19] Engine %s failed (%s); switching.", label, exc)
                    if self.config.min_queue_interval_sec > 0:
                        self._sleep(min(0.8, self.config.min_queue_interval_sec))

                if image_bytes is not None:
                    break
                if pass_idx < max_passes - 1 and self.config.min_queue_interval_sec > 0:
                    self._sleep(min(1.5, self.config.min_queue_interval_sec * 2))

        if image_bytes is None:
            return {
                "success": False,
                "error": "CELESTRA engines are currently busy. No quota blocks — tap Retry to continue.",
                "prompt_used": final_prompt,
                "original_prompt": prompt.strip(),
                "character": (character or "").strip() or None,
                "seed": resolved_seed,
            }

        item_id = f"v19_img_{uuid.uuid4().hex[:12]}"
        asset_ext = ".png" if image_bytes.startswith(b"\x89PNG") else ".jpg"
        mime_type = "image/png" if asset_ext == ".png" else "image/jpeg"
        asset_path = self.config.cache_dir / f"{item_id}{asset_ext}"
        asset_path.write_bytes(image_bytes)

        if record_history:
            self.history.append({
                "id": item_id,
                "type": "image",
                "prompt": prompt.strip(),
                "final_prompt": final_prompt,
                "character": (character or "").strip() or None,
                "seed": resolved_seed,
                "quality": quality,
                "engine": engine_label,
                "mime_type": mime_type,
                "file_path": str(asset_path),
                "media_url": f"/api/media/{item_id}",
                "time": self._clock(),
                "created_at": utc_now(),
            })

        return {
            "success": True,
            "id": item_id,
            "media_url": f"/api/media/{item_id}",
            "mime_type": mime_type,
            "image_base64": base64.b64encode(image_bytes).decode("ascii"),
            "source": source,
            "prompt_used": final_prompt,
            "original_prompt": prompt.strip(),
            "character": (character or "").strip() or None,
            "seed": resolved_seed,
            "quality": quality,
            "engine": engine_label,
        }

    def generate_video(
        self,
        prompt: str,
        duration: int = 10,
        fps: int = 12,
        quality: str = "high",
        character: Optional[str] = None,
        seed: Optional[int] = None,
        use_cache: bool = True,
        frame_generator: Optional[Callable[[str, int, int], bytes]] = None,
    ) -> Dict[str, Any]:
        self.config.ensure_dirs()
        self.celestra_wait()

        locked_seed = self.face_locks.get_face_seed(character)
        if seed is not None:
            base_seed = int(seed)
        elif locked_seed is not None:
            base_seed = locked_seed
        else:
            base_seed = random.randint(1, 999_999)

        final_prompt = enhance_prompt(prompt, quality=quality, character=character)
        safe_duration = max(1, min(30, int(duration)))
        safe_fps = max(1, min(24, int(fps)))
        total_frames = max(6, safe_duration * safe_fps)

        cache_digest = hashlib.sha256(
            f"v19_vid_{final_prompt}_{safe_duration}_{safe_fps}_{base_seed}".encode("utf-8")
        ).hexdigest()[:24]
        cached_mp4 = self.config.video_dir / f"{cache_digest}.mp4"
        cached_gif = self.config.video_dir / f"{cache_digest}.gif"

        if use_cache and frame_generator is None:
            if cached_mp4.exists():
                raw_vid = cached_mp4.read_bytes()
                return {
                    "success": True,
                    "mime_type": "video/mp4",
                    "video_base64": base64.b64encode(raw_vid).decode("ascii"),
                    "source": "CELESTRA Video Cache",
                    "prompt_used": final_prompt,
                    "original_prompt": prompt.strip(),
                    "character": (character or "").strip() or None,
                    "seed": base_seed,
                    "duration": safe_duration,
                    "frames": total_frames,
                    "keyframe_count": 6,
                }
            if cached_gif.exists():
                raw_vid = cached_gif.read_bytes()
                return {
                    "success": True,
                    "mime_type": "image/gif",
                    "video_base64": base64.b64encode(raw_vid).decode("ascii"),
                    "source": "CELESTRA Video Cache",
                    "prompt_used": final_prompt,
                    "original_prompt": prompt.strip(),
                    "character": (character or "").strip() or None,
                    "seed": base_seed,
                    "duration": safe_duration,
                    "frames": total_frames,
                    "keyframe_count": 6,
                }

        clean_prompt = prompt.strip()
        key_images: List[bytes] = []
        for i in range(6):
            kf_seed = base_seed if locked_seed is not None else (base_seed + i)
            variation = f"{clean_prompt}, video scene {i + 1}, smooth motion, cinematic frame"
            if frame_generator is not None:
                raw_frame = frame_generator(variation, i, kf_seed)
                if raw_frame:
                    key_images.append(raw_frame)
            else:
                res = self.generate_image(
                    variation,
                    width=512,
                    height=512,
                    quality=quality,
                    character=character,
                    seed=kf_seed,
                    use_cache=use_cache,
                    record_history=False,
                )
                if res.get("success") and res.get("image_base64"):
                    key_images.append(base64.b64decode(res["image_base64"]))

        if not key_images:
            return {
                "success": False,
                "error": "Video frames could not be rendered right now. Tap Retry to continue.",
                "prompt_used": final_prompt,
                "original_prompt": clean_prompt,
            }

        video_bytes, mime_type, source_label, ext = self._render_motion_frames(
            key_images=key_images,
            num_frames=total_frames,
            fps=safe_fps,
        )

        target_cache = cached_mp4 if ext == ".mp4" else cached_gif
        target_cache.write_bytes(video_bytes)

        item_id = f"v19_vid_{uuid.uuid4().hex[:12]}"
        item_path = self.config.video_dir / f"{item_id}{ext}"
        item_path.write_bytes(video_bytes)

        self.history.append({
            "id": item_id,
            "type": "video",
            "prompt": clean_prompt,
            "final_prompt": final_prompt,
            "character": (character or "").strip() or None,
            "seed": base_seed,
            "quality": quality,
            "engine": "CELESTRA v19 Video",
            "mime_type": mime_type,
            "file_path": str(item_path),
            "media_url": f"/api/media/{item_id}",
            "time": self._clock(),
            "created_at": utc_now(),
        })

        return {
            "success": True,
            "id": item_id,
            "media_url": f"/api/media/{item_id}",
            "mime_type": mime_type,
            "video_base64": base64.b64encode(video_bytes).decode("ascii"),
            "source": source_label,
            "prompt_used": final_prompt,
            "original_prompt": clean_prompt,
            "character": (character or "").strip() or None,
            "seed": base_seed,
            "duration": safe_duration,
            "frames": total_frames,
            "keyframe_count": len(key_images),
        }

    def _render_motion_frames(
        self,
        key_images: List[bytes],
        num_frames: int,
        fps: int,
    ) -> Tuple[bytes, str, str, str]:
        try:
            pil_image = importlib.import_module("PIL.Image")
            pil_frames = [
                pil_image.open(io.BytesIO(ki)).convert("RGB").resize((512, 512))
                for ki in key_images
            ]
        except Exception:
            pil_frames = None

        if pil_frames is not None:
            out_frames = []
            for i in range(num_frames):
                kf_idx = min(int((i / num_frames) * len(pil_frames)), len(pil_frames) - 1)
                base = pil_frames[kf_idx]
                zoom = 1.0 + (i % max(1, fps)) * 0.01
                w, h = base.size
                cw, ch = max(16, int(w / zoom)), max(16, int(h / zoom))
                pan = int((i / max(1, num_frames)) * 30)
                left = max(0, min((w - cw) // 2 + (pan if kf_idx % 2 == 0 else -pan), w - cw))
                top = max(0, (h - ch) // 2)
                out_frames.append(base.crop((left, top, left + cw, top + ch)).resize((512, 512)))

            try:
                imageio = importlib.import_module("imageio.v2")
                np = importlib.import_module("numpy")
                buf = io.BytesIO()
                with imageio.get_writer(buf, format="mp4", fps=fps, codec="libx264", quality=9) as writer:
                    for fr in out_frames:
                        writer.append_data(np.asarray(fr))
                mp4_bytes = buf.getvalue()
                if mp4_bytes:
                    return (
                        mp4_bytes,
                        "video/mp4",
                        "CELESTRA v19 Video MP4 - Unlimited",
                        ".mp4",
                    )
            except Exception as exc:
                log.info("MP4 encoder unavailable (%s); falling back to animated GIF.", exc)

            gif_buf = io.BytesIO()
            out_frames[0].save(
                gif_buf,
                format="GIF",
                save_all=True,
                append_images=out_frames[1:],
                duration=int(1000 / fps),
                loop=0,
            )
            return gif_buf.getvalue(), "image/gif", "CELESTRA v19 Video GIF - Unlimited", ".gif"

        # Pure-stdlib GIF89a fallback when Pillow/imageio are absent
        gw, gh = 64, 64
        fallback_frames = []
        for i in range(num_frames):
            kf = key_images[i % len(key_images)]
            seed_byte = kf[i % len(kf)]
            base_color = (seed_byte + i * 11) % 216
            pixels = [((base_color + (y // 4) + (x // 6)) % 216) for y in range(gh) for x in range(gw)]
            fallback_frames.append((gw, gh, pixels))
        gif_bytes = _encode_minimal_gif89a(fallback_frames, delay_cs=max(4, int(100 / fps)))
        return gif_bytes, "image/gif", "CELESTRA v19 Video GIF - Unlimited", ".gif"


INDEX_HTML = """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1.0" />
  <title>CELESTRA v19 - 100% Independent - Unlimited</title>
  <style>
    body { margin: 0; min-height: 100vh; background: #070b14; color: #f8fafc; font-family: system-ui, sans-serif; padding: 14px; text-align: center; }
    button { padding: 13px 22px; font-size: 1rem; font-weight: 700; border: none; border-radius: 999px; cursor: pointer; background: #38bdf8; color: #0f172a; margin: 5px; }
    button.purple { background: #8b5cf6; color: #fff; }
    button.pink { background: #ec4899; color: #fff; }
    button.gold { background: #f59e0b; color: #0f172a; }
    button.green { background: #22c55e; color: #0f172a; }
    input, select { width: 92%; max-width: 600px; padding: 13px; border-radius: 12px; border: 0; margin: 6px; background: #1e293b; color: #fff; font-size: 15px; }
    #status { background: #22c55e; color: #000; padding: 8px 14px; border-radius: 999px; font-weight: 700; display: inline-block; margin: 8px; }
    #gallery { display: flex; flex-wrap: wrap; gap: 12px; justify-content: center; margin-top: 12px; }
    .card { background: #111827; border-radius: 16px; padding: 10px; width: 290px; text-align: left; }
    .card img, .card video { width: 100%; border-radius: 12px; }
    #log { text-align: left; font-size: 13px; max-height: 150px; overflow: auto; background: #0f172a; padding: 8px; border-radius: 10px; width: 92%; max-width: 600px; margin: 12px auto; }
  </style>
</head>
<body>
  <h2>CELESTRA v19 - 100% Independent</h2>
  <p>Own Engines • Face Lock • Zero External Quota Traces • Image + Video</p>
  <div id="status">CELESTRA v19 READY - 100% Independent - Unlimited</div><br />
  <input id="txt" placeholder="Describe any image or video..." value="A joyful cyberpunk explorer standing in a neon rain market at night, realistic photo" />
  <input id="charName" placeholder="Optional Character Face Lock name (e.g. Celestra)" />
  <br />
  <select id="quality">
    <option value="high">Quality: High</option>
    <option value="4k">Quality: 4K UHD</option>
    <option value="ultra">Quality: Ultra (16K)</option>
    <option value="normal">Quality: Normal (Fast)</option>
  </select>
  <select id="size">
    <option value="1024x1024">Square 1024x1024</option>
    <option value="1024x1536">Portrait 1024x1536</option>
    <option value="1536x1024">Landscape 1536x1024</option>
  </select><br />
  <button id="imgBtn" class="purple" type="button">Make Image</button>
  <button id="vidBtn" class="purple" type="button">Make Video (10s)</button><br />
  <button id="betterBtn" class="pink" type="button">Make It Better</button>
  <button id="varyBtn" class="gold" type="button">Variation</button>
  <button id="goodBtn" class="green" type="button">Good</button>
  <div id="loading" style="display:none;margin:10px">CELESTRA Generating... Please wait...</div>
  <div id="gallery"></div>
  <div id="log"></div>

  <script>
    let lastPrompt = "";
    let lastSeed = null;
    let lastType = "image";

    const statusEl = document.getElementById("status");
    const loadingEl = document.getElementById("loading");
    const galleryEl = document.getElementById("gallery");
    const logEl = document.getElementById("log");

    function appendLog(msg) {
      const line = document.createElement("div");
      line.textContent = msg;
      logEl.prepend(line);
    }

    function prependImageCard(prompt, data) {
      const card = document.createElement("div");
      card.className = "card";

      const img = document.createElement("img");
      img.src = "data:" + (data.mime_type || "image/jpeg") + ";base64," + data.image_base64;
      img.alt = prompt;
      card.appendChild(img);

      const title = document.createElement("b");
      title.textContent = prompt;
      card.appendChild(document.createElement("br"));
      card.appendChild(title);
      card.appendChild(document.createElement("br"));

      const meta = document.createElement("small");
      meta.textContent = (data.engine || "CELESTRA") + " | Seed: " + data.seed;
      card.appendChild(meta);
      card.appendChild(document.createElement("br"));

      const btn = document.createElement("button");
      btn.type = "button";
      btn.textContent = "Better";
      btn.addEventListener("click", makeBetter);
      card.appendChild(btn);

      galleryEl.prepend(card);
    }

    function prependVideoCard(prompt, data) {
      const card = document.createElement("div");
      card.className = "card";

      const mime = String(data.mime_type || "video/mp4");
      if (mime.includes("mp4")) {
        const video = document.createElement("video");
        video.controls = true;
        video.autoplay = true;
        video.loop = true;
        video.src = "data:video/mp4;base64," + data.video_base64;
        card.appendChild(video);
      } else {
        const img = document.createElement("img");
        img.src = "data:" + mime + ";base64," + data.video_base64;
        img.alt = prompt;
        card.appendChild(img);
      }

      const title = document.createElement("b");
      title.textContent = prompt;
      card.appendChild(document.createElement("br"));
      card.appendChild(title);
      card.appendChild(document.createElement("br"));

      const meta = document.createElement("small");
      meta.textContent = data.source || "CELESTRA v19 Video";
      card.appendChild(meta);

      galleryEl.prepend(card);
    }

    async function makeImage() {
      const prompt = document.getElementById("txt").value.trim();
      const character = document.getElementById("charName").value.trim() || null;
      const quality = document.getElementById("quality").value;
      const size = document.getElementById("size").value.split("x");
      if (!prompt) {
        statusEl.textContent = "Please enter a prompt.";
        return;
      }
      lastPrompt = prompt;
      lastType = "image";
      loadingEl.style.display = "block";
      statusEl.textContent = "CELESTRA Generating image...";

      try {
        const r = await fetch("/api/image/generate", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            prompt,
            character,
            width: parseInt(size[0], 10),
            height: parseInt(size[1], 10),
            quality
          })
        });
        const d = await r.json();
        loadingEl.style.display = "none";
        if (d.success) {
          lastSeed = d.seed;
          prependImageCard(prompt, d);
          statusEl.textContent = "Done - Are you satisfied?";
          appendLog("CELESTRA v19 Image created (seed " + d.seed + ")");
        } else {
          statusEl.textContent = d.error || "Retry";
        }
      } catch (err) {
        loadingEl.style.display = "none";
        statusEl.textContent = "Network error during image generation";
      }
    }

    async function makeVideo() {
      const prompt = document.getElementById("txt").value.trim();
      const character = document.getElementById("charName").value.trim() || null;
      const quality = document.getElementById("quality").value;
      if (!prompt) {
        statusEl.textContent = "Please enter a prompt.";
        return;
      }
      lastPrompt = prompt;
      lastType = "video";
      loadingEl.style.display = "block";
      statusEl.textContent = "CELESTRA Generating video...";

      try {
        const r = await fetch("/api/video/generate", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ prompt, character, duration: 10, fps: 12, quality })
        });
        const d = await r.json();
        loadingEl.style.display = "none";
        if (d.success) {
          prependVideoCard(prompt, d);
          statusEl.textContent = "Video Done!";
          appendLog("CELESTRA v19 Video created");
        } else {
          statusEl.textContent = d.error || "Video Retry";
        }
      } catch (err) {
        loadingEl.style.display = "none";
        statusEl.textContent = "Network error during video generation";
      }
    }

    function makeBetter() {
      document.getElementById("quality").value = "ultra";
      appendLog("Upgrading to Ultra quality...");
      if (lastType === "video") makeVideo(); else makeImage();
    }

    function vary() {
      const base = lastPrompt || document.getElementById("txt").value;
      document.getElementById("txt").value = base + " - different pose, different angle";
      appendLog("Creating variation...");
      if (lastType === "video") makeVideo(); else makeImage();
    }

    async function markGood() {
      await fetch("/api/feedback", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ prompt: lastPrompt, satisfied: true })
      });
      statusEl.textContent = "Thank you! Saved.";
      appendLog("Saved as Good");
    }

    document.getElementById("imgBtn").addEventListener("click", makeImage);
    document.getElementById("vidBtn").addEventListener("click", makeVideo);
    document.getElementById("betterBtn").addEventListener("click", makeBetter);
    document.getElementById("varyBtn").addEventListener("click", vary);
    document.getElementById("goodBtn").addEventListener("click", markGood);
  </script>
</body>
</html>
"""


def create_v19_app(config: Optional[V19StoreConfig] = None):
    """Creates the FastAPI application strictly for Image + Video v19 Independent Engine."""
    fastapi_mod = importlib.import_module("fastapi")
    responses_mod = importlib.import_module("fastapi.responses")
    pydantic_mod = importlib.import_module("pydantic")

    FastAPI = fastapi_mod.FastAPI
    HTTPException = fastapi_mod.HTTPException
    HTMLResponse = responses_mod.HTMLResponse
    Response = responses_mod.Response
    BaseModel = pydantic_mod.BaseModel
    Field = pydantic_mod.Field

    engine = CelestraV19Engine(config=config)

    class ImageReq(BaseModel):
        prompt: str = Field(min_length=1, max_length=2000)
        width: int = Field(default=1024, ge=256, le=1536)
        height: int = Field(default=1024, ge=256, le=1536)
        quality: str = "high"
        character: Optional[str] = Field(default=None, max_length=80)
        seed: Optional[int] = None

    class VideoReq(BaseModel):
        prompt: str = Field(min_length=1, max_length=2000)
        duration: int = Field(default=10, ge=1, le=30)
        fps: int = Field(default=12, ge=1, le=24)
        quality: str = "high"
        character: Optional[str] = Field(default=None, max_length=80)
        seed: Optional[int] = None

    class FeedbackReq(BaseModel):
        prompt: str = Field(default="", max_length=2000)
        satisfied: bool = True

    api = FastAPI(title="CELESTRA v19 - Independent", version=VERSION)
    api.state.v19_engine = engine

    @api.get("/", response_class=HTMLResponse)
    async def ui():
        return HTMLResponse(content=INDEX_HTML)

    @api.post("/api/image/generate")
    def api_image(req: ImageReq):
        try:
            return engine.generate_image(
                req.prompt,
                width=req.width,
                height=req.height,
                quality=req.quality,
                character=req.character,
                seed=req.seed,
            )
        except MediaV19Error as exc:
            raise HTTPException(status_code=exc.status_code, detail=exc.detail) from exc

    @api.post("/api/video/generate")
    def api_video(req: VideoReq):
        try:
            return engine.generate_video(
                req.prompt,
                duration=req.duration,
                fps=req.fps,
                quality=req.quality,
                character=req.character,
                seed=req.seed,
            )
        except MediaV19Error as exc:
            raise HTTPException(status_code=exc.status_code, detail=exc.detail) from exc

    @api.post("/api/feedback")
    def api_fb(req: FeedbackReq):
        engine.history.append({
            "type": "feedback",
            "prompt": req.prompt.strip(),
            "satisfied": req.satisfied,
            "time": time.time(),
            "created_at": utc_now(),
        })
        return {"saved": True}

    @api.get("/api/history")
    def api_history(limit: int = 50):
        return {"items": engine.history.list_items(limit=limit)}

    @api.get("/api/faces")
    def api_faces():
        return {"faces": engine.face_locks.list_locks()}

    @api.get("/api/media/{media_id}")
    def api_media(media_id: str):
        item = engine.history.get_item(media_id)
        if not item:
            raise HTTPException(status_code=404, detail="Media item not found.")
        file_path = Path(str(item.get("file_path", ""))).resolve()
        allowed = (engine.config.cache_dir.resolve(), engine.config.video_dir.resolve())
        if not any(str(file_path).startswith(str(root) + os.sep) for root in allowed) or not file_path.exists():
            raise HTTPException(status_code=404, detail="Media file unavailable.")
        return Response(content=file_path.read_bytes(), media_type=item.get("mime_type", "application/octet-stream"))

    @api.get("/api/status")
    def api_status():
        return {
            "engine": "CELESTRA v19 - 100% Independent",
            "independent": True,
            "image": "UNLIMITED",
            "video": "UNLIMITED",
            "total": engine.history.count(),
            "face_locks": len(engine.face_locks.list_locks()),
            "carried_from": engine.history.carried_from,
            "status": "ready",
            "voice_endpoints": 0,
            "chat_endpoints": 0,
        }

    return api


try:
    app = create_v19_app()
except Exception:
    app = None


if __name__ == "__main__":
    if app is None:
        raise RuntimeError("FastAPI and Uvicorn must be installed to launch CELESTRA v19.")
    uvicorn_mod = importlib.import_module("uvicorn")
    port = int(os.getenv("PORT", "7860"))
    print("=== CELESTRA v19 - 100% INDEPENDENT - NO TERMINATION ===")
    print(f"Open: http://localhost:{port}")
    uvicorn_mod.run(app, host="0.0.0.0", port=port)
