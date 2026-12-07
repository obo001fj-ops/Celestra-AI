# ============================================================
# CELESTRA IMAGE + VIDEO v16 — PURE MEDIA ENGINE
# ONLY IMAGE & VIDEO GENERATION (ZERO VOICE / CHAT MIXING)
# Local SD (SD_URL) + Pollinations Fallback + 4-Keyframe Ken Burns Video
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
import re
import threading
import time
import uuid
from dataclasses import dataclass
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Callable, Dict, List, Optional, Tuple
from urllib.parse import quote, urlparse

APP_NAME = "CELESTRA MEDIA"
VERSION = "16.0 PURE"

log = logging.getLogger("CELESTRA_MEDIA_V16")

BASE_NEGATIVE_PROMPT = (
    "blurry, low quality, worst quality, pixelated, jpeg artifacts, distorted anatomy, "
    "deformed face, extra limbs, mutated hands, text watermark, signature, logo, cropped frame"
)

STYLE_MODIFIERS: Dict[str, str] = {
    "cinematic": "cinematic lighting, ultra detailed, 35mm film aesthetic, dramatic depth of field, high dynamic range",
    "photorealistic": "photorealistic, raw photo, natural lighting, sharp focus, fine skin and surface textures, 8k",
    "anime": "vibrant anime illustration, crisp cel shading, expressive colors, studio quality composition",
    "portrait": "editorial studio portrait, soft key light, crisp eyes, shallow depth of field, natural tones",
    "3d_render": "octane 3d render, physically based shading, global illumination, clean studio lighting",
    "oil_painting": "classical oil painting on canvas, expressive brushwork, rich pigments, gallery lighting",
    "cyberpunk": "neon reflections, atmospheric rain mist, futuristic architecture, high-contrast teal and magenta light",
    "fantasy": "ethereal volumetric light, richly detailed worldbuilding, sweeping epic composition",
    "minimalist": "clean minimalist composition, balanced negative space, refined modern color harmony",
    "none": "",
}


def utc_now() -> str:
    return datetime.now(timezone.utc).isoformat()


def _is_valid_http_url(raw_url: str) -> bool:
    if not raw_url or not isinstance(raw_url, str):
        return False
    parsed = urlparse(raw_url.strip())
    return parsed.scheme in ("http", "https") and bool(parsed.netloc)


def _get_requests():
    return importlib.import_module("requests")


class MediaServiceError(RuntimeError):
    """Domain error mapped cleanly to HTTP status codes inside FastAPI."""

    def __init__(self, status_code: int, detail: str):
        super().__init__(detail)
        self.status_code = status_code
        self.detail = detail


@dataclass
class MediaStoreConfig:
    base_dir: Path
    cache_dir: Path
    video_dir: Path
    history_path: Path
    sd_url: str = ""
    request_timeout: int = 45

    @classmethod
    def from_env(cls, base_override: Optional[str | Path] = None) -> "MediaStoreConfig":
        root = Path(
            base_override
            or os.getenv("CELESTRA_MEDIA_DIR")
            or "./celestra_media_data"
        ).resolve()
        cache_dir = Path(os.getenv("CELESTRA_IMAGE_CACHE", str(root / "image_cache"))).resolve()
        video_dir = Path(os.getenv("CELESTRA_VIDEO_CACHE", str(root / "video_cache"))).resolve()
        history_path = Path(os.getenv("CELESTRA_MEDIA_HISTORY", str(root / "media_history.json"))).resolve()
        sd_url = os.getenv("SD_URL", "").strip()
        timeout = int(os.getenv("CELESTRA_MEDIA_TIMEOUT", "45"))
        return cls(
            base_dir=root,
            cache_dir=cache_dir,
            video_dir=video_dir,
            history_path=history_path,
            sd_url=sd_url if _is_valid_http_url(sd_url) else "",
            request_timeout=max(5, min(180, timeout)),
        )

    def ensure_dirs(self) -> None:
        self.base_dir.mkdir(parents=True, exist_ok=True)
        self.cache_dir.mkdir(parents=True, exist_ok=True)
        self.video_dir.mkdir(parents=True, exist_ok=True)
        self.history_path.parent.mkdir(parents=True, exist_ok=True)


def build_prompt(prompt: str, style: str = "cinematic", enhance: bool = True) -> str:
    """
    Preserves every word of the user's original prompt while optionally appending
    clean visual quality descriptors for the selected style.
    """
    raw = (prompt or "").strip()
    if not raw:
        raise MediaServiceError(400, "Prompt cannot be empty.")
    if len(raw) > 2000:
        raise MediaServiceError(400, "Prompt exceeds maximum length (2000 characters).")

    if not enhance:
        return raw

    style_key = (style or "cinematic").strip().lower().replace(" ", "_")
    modifier = STYLE_MODIFIERS.get(style_key, STYLE_MODIFIERS["cinematic"])
    if not modifier:
        return raw
    return f"{raw}, {modifier}"


def build_negative(extra: str = "") -> str:
    clean_extra = (extra or "").strip()
    if not clean_extra:
        return BASE_NEGATIVE_PROMPT
    return f"{BASE_NEGATIVE_PROMPT}, {clean_extra}"


def _clamp_dimension(value: int, default: int = 768) -> int:
    try:
        v = int(value)
    except (TypeError, ValueError):
        v = default
    v = max(256, min(1536, v))
    return v - (v % 8)


def _clamp_steps(value: int, default: int = 24) -> int:
    try:
        v = int(value)
    except (TypeError, ValueError):
        v = default
    return max(1, min(50, v))


class MediaHistoryStore:
    def __init__(self, history_path: Path):
        self.history_path = history_path
        self._lock = threading.Lock()

    def _read_all_unlocked(self) -> Dict[str, Any]:
        if not self.history_path.exists():
            return {"items": [], "feedback": []}
        try:
            data = json.loads(self.history_path.read_text(encoding="utf-8"))
            if isinstance(data, dict):
                data.setdefault("items", [])
                data.setdefault("feedback", [])
                return data
        except Exception as exc:
            log.warning("Failed to read media history: %s", exc)
        return {"items": [], "feedback": []}

    def _write_all_unlocked(self, data: Dict[str, Any]) -> None:
        self.history_path.parent.mkdir(parents=True, exist_ok=True)
        tmp = self.history_path.with_suffix(".tmp")
        tmp.write_text(json.dumps(data, indent=2), encoding="utf-8")
        tmp.replace(self.history_path)

    def add_item(self, item: Dict[str, Any]) -> Dict[str, Any]:
        with self._lock:
            data = self._read_all_unlocked()
            items: List[Dict[str, Any]] = data["items"]
            items.insert(0, item)
            if len(items) > 200:
                del items[200:]
            self._write_all_unlocked(data)
        return item

    def get_item(self, item_id: str) -> Optional[Dict[str, Any]]:
        clean_id = (item_id or "").strip()
        if not re.fullmatch(r"[A-Za-z0-9_\-]{4,64}", clean_id):
            return None
        with self._lock:
            data = self._read_all_unlocked()
            for item in data["items"]:
                if item.get("id") == clean_id:
                    return dict(item)
        return None

    def list_items(self, limit: int = 40) -> List[Dict[str, Any]]:
        bounded = max(1, min(100, int(limit)))
        with self._lock:
            data = self._read_all_unlocked()
            return [dict(x) for x in data["items"][:bounded]]

    def record_feedback(
        self,
        item_id: str,
        score: float,
        liked: bool,
        comment: str = "",
    ) -> Dict[str, Any]:
        clean_id = (item_id or "").strip()
        bounded_score = max(0.0, min(5.0, float(score)))
        clean_comment = (comment or "").strip()[:500]
        entry = {
            "id": uuid.uuid4().hex[:12],
            "item_id": clean_id,
            "score": round(bounded_score, 2),
            "liked": bool(liked),
            "comment": clean_comment,
            "created_at": utc_now(),
        }
        with self._lock:
            data = self._read_all_unlocked()
            found = False
            for item in data["items"]:
                if item.get("id") == clean_id:
                    item["satisfaction_score"] = entry["score"]
                    item["liked"] = entry["liked"]
                    if clean_comment:
                        item["feedback_comment"] = clean_comment
                    found = True
                    break
            if not found:
                raise MediaServiceError(404, f"Media item '{clean_id}' not found.")
            data["feedback"].insert(0, entry)
            if len(data["feedback"]) > 400:
                del data["feedback"][400:]
            self._write_all_unlocked(data)
        return entry

    def stats(self) -> Dict[str, Any]:
        with self._lock:
            data = self._read_all_unlocked()
            items = data["items"]
            feedback = data["feedback"]
            img_count = sum(1 for i in items if i.get("kind") == "image")
            vid_count = sum(1 for i in items if i.get("kind") == "video")
            scores = [float(f["score"]) for f in feedback if "score" in f]
            avg = round(sum(scores) / len(scores), 2) if scores else None
            return {
                "image_count": img_count,
                "video_count": vid_count,
                "total_items": len(items),
                "feedback_count": len(feedback),
                "average_satisfaction": avg,
            }


def _encode_minimal_gif89a(frames_rgb: List[Tuple[int, int, List[int]]], delay_cs: int = 8) -> bytes:
    """
    Pure-Python stdlib fallback GIF89a animated encoder for environments where
    Pillow/imageio are unavailable. Produces a valid animated GIF stream.
    frames_rgb: list of (width, height, list_of_256_palette_indices) or raw RGB tuples.
    """
    # Use a fixed 6x6x6 web-safe 216-color + grayscale palette (256 entries)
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
    out.append(0xF7)  # Global Color Table present, 8 bits/pixel (256 colors)
    out.append(0)     # Background color index
    out.append(0)     # Pixel aspect ratio
    out.extend(palette)

    # Netscape 2.0 looping extension
    out.extend(b"\x21\xff\x0bNETSCAPE2.0\x03\x01\x00\x00\x00")

    def lzw_encode_uncompressed(indices: List[int]) -> bytes:
        # Emit LZW stream using clear codes so every byte fits cleanly without compression tables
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


class CelestraMediaEngine:
    """Pure Image + Video v16 Engine."""

    def __init__(
        self,
        config: Optional[MediaStoreConfig] = None,
        http_client: Optional[Any] = None,
    ):
        self.config = config or MediaStoreConfig.from_env()
        self.config.ensure_dirs()
        self.history = MediaHistoryStore(self.config.history_path)
        self._http_client = http_client

    def _requests(self):
        return self._http_client if self._http_client is not None else _get_requests()

    def _fetch_from_local_sd(
        self,
        final_prompt: str,
        negative_prompt: str,
        width: int,
        height: int,
        steps: int,
        seed: Optional[int],
    ) -> Optional[Tuple[bytes, str]]:
        sd_url = self.config.sd_url
        if not _is_valid_http_url(sd_url):
            return None

        endpoint = f"{sd_url.rstrip('/')}/sdapi/v1/txt2img"
        payload: Dict[str, Any] = {
            "prompt": final_prompt,
            "negative_prompt": negative_prompt,
            "width": width,
            "height": height,
            "steps": steps,
            "cfg_scale": 7.0,
        }
        if seed is not None:
            payload["seed"] = int(seed)

        req_lib = self._requests()
        try:
            resp = req_lib.post(endpoint, json=payload, timeout=self.config.request_timeout)
            if resp.status_code != 200:
                log.warning("Local SD returned HTTP %s; falling back to Pollinations.", resp.status_code)
                return None
            data = resp.json()
            images = data.get("images") or []
            if not images:
                return None
            raw_b64 = str(images[0]).split(",", 1)[-1]
            decoded = base64.b64decode(raw_b64)
            if not decoded:
                return None
            return decoded, "image/png"
        except Exception as exc:
            log.warning("Local SD request failed (%s); falling back to Pollinations.", exc)
            return None

    def _fetch_from_pollinations(
        self,
        final_prompt: str,
        negative_prompt: str,
        width: int,
        height: int,
        seed: Optional[int],
    ) -> Tuple[bytes, str]:
        encoded_prompt = quote(final_prompt, safe="")
        params = [
            f"width={width}",
            f"height={height}",
            f"nologo=true",
            f"negative={quote(negative_prompt, safe='')}",
        ]
        if seed is not None:
            params.append(f"seed={int(seed)}")
        url = f"https://image.pollinations.ai/prompt/{encoded_prompt}?{'&'.join(params)}"

        req_lib = self._requests()
        try:
            resp = req_lib.get(url, timeout=self.config.request_timeout)
        except Exception as exc:
            raise MediaServiceError(502, f"Image generation request failed: {exc}") from exc

        if getattr(resp, "status_code", 0) == 429:
            raise MediaServiceError(429, "Upstream image generator rate-limited (429). Please retry shortly.")
        if getattr(resp, "status_code", 0) != 200:
            raise MediaServiceError(502, f"Upstream image generator returned HTTP {getattr(resp, 'status_code', 0)}.")

        content = getattr(resp, "content", b"")
        if not content or len(content) < 32:
            raise MediaServiceError(502, "Upstream image generator returned an empty image payload.")

        headers = getattr(resp, "headers", {}) or {}
        ctype = str(headers.get("Content-Type") or headers.get("content-type") or "image/jpeg").split(";")[0].strip()
        if not ctype.startswith("image/"):
            ctype = "image/png" if content.startswith(b"\x89PNG") else "image/jpeg"
        return content, ctype

    def generate_image(
        self,
        prompt: str,
        style: str = "cinematic",
        enhance: bool = True,
        negative_extra: str = "",
        width: int = 768,
        height: int = 768,
        steps: int = 24,
        seed: Optional[int] = None,
        use_cache: bool = True,
        record_history: bool = True,
    ) -> Dict[str, Any]:
        self.config.ensure_dirs()
        final_prompt = build_prompt(prompt, style=style, enhance=enhance)
        negative_prompt = build_negative(negative_extra)
        safe_w = _clamp_dimension(width, 768)
        safe_h = _clamp_dimension(height, 768)
        safe_steps = _clamp_steps(steps, 24)

        cache_key = hashlib.sha256(
            json.dumps(
                {
                    "prompt": final_prompt,
                    "negative": negative_prompt,
                    "w": safe_w,
                    "h": safe_h,
                    "steps": safe_steps,
                    "seed": seed,
                },
                sort_keys=True,
            ).encode("utf-8")
        ).hexdigest()[:24]

        cached_file = self.config.cache_dir / f"{cache_key}.bin"
        cached_meta = self.config.cache_dir / f"{cache_key}.json"

        image_bytes: Optional[bytes] = None
        mime_type = "image/jpeg"
        provider = "cache"

        if use_cache and cached_file.exists() and cached_meta.exists():
            try:
                meta = json.loads(cached_meta.read_text(encoding="utf-8"))
                image_bytes = cached_file.read_bytes()
                mime_type = meta.get("mime_type", "image/jpeg")
            except Exception:
                image_bytes = None

        if image_bytes is None:
            sd_result = self._fetch_from_local_sd(
                final_prompt=final_prompt,
                negative_prompt=negative_prompt,
                width=safe_w,
                height=safe_h,
                steps=safe_steps,
                seed=seed,
            )
            if sd_result is not None:
                image_bytes, mime_type = sd_result
                provider = "local_sd"
            else:
                image_bytes, mime_type = self._fetch_from_pollinations(
                    final_prompt=final_prompt,
                    negative_prompt=negative_prompt,
                    width=safe_w,
                    height=safe_h,
                    seed=seed,
                )
                provider = "pollinations"

            cached_file.write_bytes(image_bytes)
            cached_meta.write_text(
                json.dumps({"mime_type": mime_type, "provider": provider}),
                encoding="utf-8",
            )

        ext = ".png" if "png" in mime_type else ".jpg"
        item_id = f"img_{uuid.uuid4().hex[:12]}"
        asset_path = self.config.cache_dir / f"{item_id}{ext}"
        asset_path.write_bytes(image_bytes)

        record = {
            "id": item_id,
            "kind": "image",
            "original_prompt": prompt.strip(),
            "final_prompt": final_prompt,
            "negative_prompt": negative_prompt,
            "style": style,
            "width": safe_w,
            "height": safe_h,
            "seed": seed,
            "provider": provider,
            "mime_type": mime_type,
            "file_path": str(asset_path),
            "media_url": f"/api/media/{item_id}",
            "created_at": utc_now(),
        }
        if record_history:
            self.history.add_item(record)

        return {
            **record,
            "image_base64": base64.b64encode(image_bytes).decode("ascii"),
            "bytes_size": len(image_bytes),
        }

    def generate_video(
        self,
        prompt: str,
        style: str = "cinematic",
        enhance: bool = True,
        negative_extra: str = "",
        width: int = 640,
        height: int = 384,
        duration: int = 4,
        fps: int = 8,
        seed: Optional[int] = None,
        frame_generator: Optional[Callable[[str, int], bytes]] = None,
    ) -> Dict[str, Any]:
        """
        Generates 4 sequential keyframes and composes a Ken Burns zoom/pan motion clip.
        Uses imageio (MP4) -> Pillow (animated GIF) -> stdlib GIF89a fallback cleanly.
        """
        self.config.ensure_dirs()
        clean_prompt = (prompt or "").strip()
        if not clean_prompt:
            raise MediaServiceError(400, "Prompt cannot be empty.")

        safe_w = _clamp_dimension(width, 640)
        safe_h = _clamp_dimension(height, 384)
        safe_duration = max(1, min(15, int(duration)))
        safe_fps = max(1, min(24, int(fps)))
        total_frames = max(4, safe_duration * safe_fps)

        phase_cues = [
            "opening wide establishing view",
            "slow camera push in with rich lighting detail",
            "mid-motion subtle pan across subject",
            "closing atmospheric final composition",
        ]

        keyframes_bytes: List[bytes] = []
        keyframe_urls: List[str] = []
        for idx, cue in enumerate(phase_cues):
            phase_prompt = f"{clean_prompt}, {cue}"
            if frame_generator is not None:
                raw_bytes = frame_generator(phase_prompt, idx)
                keyframes_bytes.append(raw_bytes)
                kf_id = f"kf_{uuid.uuid4().hex[:10]}"
                kf_path = self.config.cache_dir / f"{kf_id}.png"
                kf_path.write_bytes(raw_bytes)
                self.history.add_item({
                    "id": kf_id,
                    "kind": "image",
                    "original_prompt": clean_prompt,
                    "final_prompt": build_prompt(phase_prompt, style=style, enhance=enhance),
                    "style": style,
                    "width": safe_w,
                    "height": safe_h,
                    "provider": "custom_frame_generator",
                    "mime_type": "image/png",
                    "file_path": str(kf_path),
                    "media_url": f"/api/media/{kf_id}",
                    "created_at": utc_now(),
                    "is_keyframe": True,
                })
                keyframe_urls.append(f"/api/media/{kf_id}")
            else:
                kf = self.generate_image(
                    prompt=phase_prompt,
                    style=style,
                    enhance=enhance,
                    negative_extra=negative_extra,
                    width=safe_w,
                    height=safe_h,
                    seed=(seed + idx) if seed is not None else None,
                    use_cache=True,
                    record_history=True,
                )
                keyframes_bytes.append(base64.b64decode(kf["image_base64"]))
                keyframe_urls.append(kf["media_url"])

        item_id = f"vid_{uuid.uuid4().hex[:12]}"
        video_bytes, mime_type, ext = self._render_ken_burns_motion(
            keyframes_bytes=keyframes_bytes,
            width=safe_w,
            height=safe_h,
            total_frames=total_frames,
            fps=safe_fps,
        )
        video_path = self.config.video_dir / f"{item_id}{ext}"
        video_path.write_bytes(video_bytes)

        record = {
            "id": item_id,
            "kind": "video",
            "original_prompt": clean_prompt,
            "final_prompt": build_prompt(clean_prompt, style=style, enhance=enhance),
            "style": style,
            "width": safe_w,
            "height": safe_h,
            "duration_sec": safe_duration,
            "fps": safe_fps,
            "frame_count": total_frames,
            "keyframe_count": len(keyframes_bytes),
            "keyframe_urls": keyframe_urls,
            "mime_type": mime_type,
            "file_path": str(video_path),
            "media_url": f"/api/media/{item_id}",
            "created_at": utc_now(),
        }
        self.history.add_item(record)
        return {
            **record,
            "video_base64": base64.b64encode(video_bytes).decode("ascii"),
            "bytes_size": len(video_bytes),
        }

    def _render_ken_burns_motion(
        self,
        keyframes_bytes: List[bytes],
        width: int,
        height: int,
        total_frames: int,
        fps: int,
    ) -> Tuple[bytes, str, str]:
        try:
            pil_image = importlib.import_module("PIL.Image")
            pil_loaded = [
                pil_image.open(io.BytesIO(raw)).convert("RGB").resize((width, height))
                for raw in keyframes_bytes
            ]
        except Exception:
            pil_loaded = None

        if pil_loaded is not None:
            rendered_pil_frames = []
            segments = max(1, len(pil_loaded) - 1)
            for f_idx in range(total_frames):
                progress = f_idx / max(1, total_frames - 1)
                seg_pos = progress * segments
                kf_idx = min(segments - 1, int(seg_pos))
                alpha = seg_pos - kf_idx

                base_img = pil_loaded[kf_idx]
                next_img = pil_loaded[kf_idx + 1]
                blended = pil_image.blend(base_img, next_img, alpha)

                # Smooth Ken Burns zoom (1.0 -> 1.14) and subtle horizontal pan
                zoom = 1.0 + 0.14 * progress
                crop_w = max(8, int(width / zoom))
                crop_h = max(8, int(height / zoom))
                max_x = max(0, width - crop_w)
                max_y = max(0, height - crop_h)
                offset_x = int(max_x * progress)
                offset_y = int(max_y * 0.5)
                cropped = blended.crop((offset_x, offset_y, offset_x + crop_w, offset_y + crop_h))
                rendered_pil_frames.append(cropped.resize((width, height)))

            # Try MP4 via imageio + numpy first
            try:
                imageio = importlib.import_module("imageio.v2")
                np = importlib.import_module("numpy")
                out_buf = io.BytesIO()
                with imageio.get_writer(out_buf, format="mp4", fps=fps) as writer:
                    for fr in rendered_pil_frames:
                        writer.append_data(np.asarray(fr))
                mp4_bytes = out_buf.getvalue()
                if mp4_bytes:
                    return mp4_bytes, "video/mp4", ".mp4"
            except Exception as exc:
                log.info("MP4 encoder unavailable (%s); encoding animated GIF.", exc)

            gif_buf = io.BytesIO()
            rendered_pil_frames[0].save(
                gif_buf,
                format="GIF",
                save_all=True,
                append_images=rendered_pil_frames[1:],
                duration=int(1000 / fps),
                loop=0,
            )
            return gif_buf.getvalue(), "image/gif", ".gif"

        # Pure-stdlib animated GIF fallback when Pillow is absent
        gw = min(96, max(16, width // 8))
        gh = min(96, max(16, height // 8))
        fallback_frames = []
        for f_idx in range(total_frames):
            seed_byte = keyframes_bytes[f_idx % len(keyframes_bytes)][f_idx % len(keyframes_bytes[f_idx % len(keyframes_bytes)])]
            base_color = (seed_byte + f_idx * 9) % 216
            pixels = [((base_color + (y // 4) + (x // 6)) % 216) for y in range(gh) for x in range(gw)]
            fallback_frames.append((gw, gh, pixels))
        gif_bytes = _encode_minimal_gif89a(fallback_frames, delay_cs=max(4, int(100 / fps)))
        return gif_bytes, "image/gif", ".gif"


INDEX_HTML = """<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>CELESTRA v16 — Pure Image + Video Studio</title>
  <style>
    :root {
      --bg: #070b14;
      --card: rgba(17, 25, 43, 0.86);
      --border: rgba(56, 189, 248, 0.28);
      --accent: #38bdf8;
      --accent2: #a855f7;
      --text: #f1f5f9;
      --muted: #94a3b8;
    }
    * { box-sizing: border-box; }
    body {
      margin: 0;
      font-family: system-ui, -apple-system, Segoe UI, Roboto, sans-serif;
      background: radial-gradient(circle at top right, #1e1b4b, var(--bg) 58%);
      color: var(--text);
      min-height: 100vh;
      padding: 24px;
    }
    .wrap { max-width: 980px; margin: 0 auto; display: grid; gap: 18px; }
    .card {
      background: var(--card);
      border: 1px solid var(--border);
      border-radius: 18px;
      padding: 18px;
      backdrop-filter: blur(12px);
    }
    h1 { margin: 0 0 6px; font-size: 1.4rem; }
    .sub { color: var(--muted); font-size: 0.9rem; margin: 0; }
    .row { display: flex; flex-wrap: wrap; gap: 10px; margin-top: 12px; align-items: center; }
    textarea, select, input {
      background: #0f172a;
      color: var(--text);
      border: 1px solid rgba(148, 163, 184, 0.35);
      border-radius: 12px;
      padding: 10px 12px;
      font-size: 0.95rem;
    }
    textarea { width: 100%; min-height: 82px; resize: vertical; }
    button {
      border: 0;
      border-radius: 12px;
      padding: 10px 16px;
      font-weight: 700;
      color: #fff;
      background: linear-gradient(135deg, var(--accent), var(--accent2));
      cursor: pointer;
    }
    button.secondary { background: #1e293b; border: 1px solid var(--border); }
    .gallery { display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: 14px; }
    .media-item {
      background: #0f172a;
      border: 1px solid rgba(148, 163, 184, 0.22);
      border-radius: 14px;
      padding: 10px;
      display: grid;
      gap: 8px;
    }
    .media-item img, .media-item video {
      width: 100%;
      border-radius: 10px;
      background: #020617;
      max-height: 280px;
      object-fit: cover;
    }
    .caption { font-size: 0.84rem; color: var(--muted); word-break: break-word; }
    .status { font-size: 0.88rem; color: var(--accent); min-height: 20px; }
  </style>
</head>
<body>
  <div class="wrap">
    <div class="card">
      <h1>CELESTRA IMAGE + VIDEO v16 (PURE)</h1>
      <p class="sub">Dedicated visual generation studio — Images &amp; 4-Keyframe Ken Burns Videos only.</p>
      <div style="margin-top:12px">
        <textarea id="promptInput" placeholder="Describe your image or video scene..."></textarea>
      </div>
      <div class="row">
        <select id="styleSelect">
          <option value="cinematic">Cinematic</option>
          <option value="photorealistic">Photorealistic</option>
          <option value="anime">Anime</option>
          <option value="portrait">Portrait</option>
          <option value="3d_render">3D Render</option>
          <option value="cyberpunk">Cyberpunk</option>
          <option value="fantasy">Fantasy</option>
          <option value="none">Raw Prompt Only</option>
        </select>
        <input id="durationInput" type="number" min="1" max="15" value="4" title="Video duration (sec)" style="width:92px" />
        <button id="genImageBtn" type="button">Generate Image</button>
        <button id="genVideoBtn" type="button" class="secondary">Generate Video</button>
      </div>
      <div id="statusLine" class="status" style="margin-top:10px"></div>
    </div>

    <div class="card">
      <div class="row" style="justify-content:space-between;margin-top:0">
        <strong>Recent Media Gallery</strong>
        <button id="refreshBtn" type="button" class="secondary">Refresh</button>
      </div>
      <div id="gallery" class="gallery" style="margin-top:12px"></div>
    </div>
  </div>

  <script>
    const statusEl = document.getElementById("statusLine");
    const galleryEl = document.getElementById("gallery");

    function setStatus(msg) {
      statusEl.textContent = msg;
    }

    function renderGallery(items) {
      while (galleryEl.firstChild) galleryEl.removeChild(galleryEl.firstChild);
      for (const item of items) {
        const card = document.createElement("div");
        card.className = "media-item";

        if (item.kind === "video" && String(item.mime_type || "").includes("mp4")) {
          const vid = document.createElement("video");
          vid.controls = true;
          vid.src = item.media_url;
          card.appendChild(vid);
        } else {
          const img = document.createElement("img");
          img.src = item.media_url;
          img.alt = item.original_prompt || "Generated media";
          card.appendChild(img);
        }

        const cap = document.createElement("div");
        cap.className = "caption";
        cap.textContent = `[${item.kind}] ${item.original_prompt || ""}`;
        card.appendChild(cap);

        const fbRow = document.createElement("div");
        fbRow.className = "row";
        const likeBtn = document.createElement("button");
        likeBtn.type = "button";
        likeBtn.className = "secondary";
        likeBtn.textContent = "Satisfied (5/5)";
        likeBtn.addEventListener("click", () => sendFeedback(item.id, 5.0, true));
        fbRow.appendChild(likeBtn);
        card.appendChild(fbRow);

        galleryEl.appendChild(card);
      }
    }

    async function loadHistory() {
      try {
        const res = await fetch("/api/history");
        const data = await res.json();
        renderGallery(data.items || []);
      } catch (e) {
        setStatus("Could not load media history.");
      }
    }

    async function generateMedia(kind) {
      const prompt = document.getElementById("promptInput").value.trim();
      const style = document.getElementById("styleSelect").value;
      const duration = Number(document.getElementById("durationInput").value || 4);
      if (!prompt) {
        setStatus("Please enter a prompt first.");
        return;
      }
      setStatus(kind === "video" ? "Rendering 4 keyframes + Ken Burns video..." : "Generating image...");
      const endpoint = kind === "video" ? "/api/video/generate" : "/api/image/generate";
      const payload = kind === "video"
        ? { prompt, style, duration, fps: 8 }
        : { prompt, style, width: 768, height: 768 };

      try {
        const res = await fetch(endpoint, {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify(payload),
        });
        const data = await res.json();
        if (!res.ok) {
          setStatus(data.detail || "Generation failed.");
          return;
        }
        setStatus(`Done (${data.kind}): ${data.id}`);
        await loadHistory();
      } catch (err) {
        setStatus("Network error during generation.");
      }
    }

    async function sendFeedback(itemId, score, liked) {
      try {
        const res = await fetch("/api/feedback", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ item_id: itemId, score, liked, comment: "" }),
        });
        if (res.ok) {
          setStatus("Saved satisfaction feedback.");
        }
      } catch (_) {}
    }

    document.getElementById("genImageBtn").addEventListener("click", () => generateMedia("image"));
    document.getElementById("genVideoBtn").addEventListener("click", () => generateMedia("video"));
    document.getElementById("refreshBtn").addEventListener("click", loadHistory);
    loadHistory();
  </script>
</body>
</html>
"""


def create_v16_app(config: Optional[MediaStoreConfig] = None):
    """Creates the FastAPI application strictly for Image + Video generation."""
    fastapi_mod = importlib.import_module("fastapi")
    responses_mod = importlib.import_module("fastapi.responses")
    pydantic_mod = importlib.import_module("pydantic")

    FastAPI = fastapi_mod.FastAPI
    HTTPException = fastapi_mod.HTTPException
    HTMLResponse = responses_mod.HTMLResponse
    JSONResponse = responses_mod.JSONResponse
    Response = responses_mod.Response
    BaseModel = pydantic_mod.BaseModel
    Field = pydantic_mod.Field

    engine = CelestraMediaEngine(config=config)

    class ImageGenerateRequest(BaseModel):
        prompt: str = Field(..., min_length=1, max_length=2000)
        style: str = Field(default="cinematic")
        enhance: bool = Field(default=True)
        negative_extra: str = Field(default="", max_length=500)
        width: int = Field(default=768, ge=256, le=1536)
        height: int = Field(default=768, ge=256, le=1536)
        steps: int = Field(default=24, ge=1, le=50)
        seed: Optional[int] = Field(default=None)

    class VideoGenerateRequest(BaseModel):
        prompt: str = Field(..., min_length=1, max_length=2000)
        style: str = Field(default="cinematic")
        enhance: bool = Field(default=True)
        negative_extra: str = Field(default="", max_length=500)
        width: int = Field(default=640, ge=256, le=1280)
        height: int = Field(default=384, ge=256, le=1280)
        duration: int = Field(default=4, ge=1, le=15)
        fps: int = Field(default=8, ge=1, le=24)
        seed: Optional[int] = Field(default=None)

    class FeedbackRequest(BaseModel):
        item_id: str = Field(..., min_length=4, max_length=64)
        score: float = Field(default=5.0, ge=0.0, le=5.0)
        liked: bool = Field(default=True)
        comment: str = Field(default="", max_length=500)

    api = FastAPI(title=f"{APP_NAME} v{VERSION}", version=VERSION)
    api.state.media_engine = engine

    @api.get("/", response_class=HTMLResponse)
    async def index():
        return HTMLResponse(INDEX_HTML)

    @api.get("/api/status")
    async def api_status():
        stats = engine.history.stats()
        return JSONResponse({
            "ok": True,
            "app": APP_NAME,
            "version": VERSION,
            "sd_configured": bool(engine.config.sd_url),
            "voice_endpoints": 0,
            "chat_endpoints": 0,
            **stats,
        })

    @api.get("/api/history")
    async def api_history(limit: int = 40):
        return JSONResponse({"ok": True, "items": engine.history.list_items(limit=limit)})

    @api.get("/api/media/{media_id}")
    async def api_media(media_id: str):
        item = engine.history.get_item(media_id)
        if not item:
            raise HTTPException(status_code=404, detail="Media item not found.")
        file_path = Path(str(item.get("file_path", ""))).resolve()
        allowed_roots = (engine.config.cache_dir.resolve(), engine.config.video_dir.resolve())
        if not any(str(file_path).startswith(str(root) + os.sep) for root in allowed_roots) or not file_path.exists():
            raise HTTPException(status_code=404, detail="Media file unavailable.")
        return Response(content=file_path.read_bytes(), media_type=item.get("mime_type", "application/octet-stream"))

    @api.post("/api/image/generate")
    async def api_image_generate(req: ImageGenerateRequest):
        try:
            result = engine.generate_image(
                prompt=req.prompt,
                style=req.style,
                enhance=req.enhance,
                negative_extra=req.negative_extra,
                width=req.width,
                height=req.height,
                steps=req.steps,
                seed=req.seed,
            )
            return JSONResponse({"ok": True, **result})
        except MediaServiceError as exc:
            raise HTTPException(status_code=exc.status_code, detail=exc.detail) from exc

    @api.post("/api/video/generate")
    async def api_video_generate(req: VideoGenerateRequest):
        try:
            result = engine.generate_video(
                prompt=req.prompt,
                style=req.style,
                enhance=req.enhance,
                negative_extra=req.negative_extra,
                width=req.width,
                height=req.height,
                duration=req.duration,
                fps=req.fps,
                seed=req.seed,
            )
            return JSONResponse({"ok": True, **result})
        except MediaServiceError as exc:
            raise HTTPException(status_code=exc.status_code, detail=exc.detail) from exc

    @api.post("/api/feedback")
    async def api_feedback(req: FeedbackRequest):
        try:
            entry = engine.history.record_feedback(
                item_id=req.item_id,
                score=req.score,
                liked=req.liked,
                comment=req.comment,
            )
            return JSONResponse({"ok": True, "feedback": entry})
        except MediaServiceError as exc:
            raise HTTPException(status_code=exc.status_code, detail=exc.detail) from exc

    return api


try:
    app = create_v16_app()
except Exception:
    app = None


if __name__ == "__main__":
    if app is None:
        raise RuntimeError("FastAPI/Uvicorn dependencies are required to launch the HTTP server.")
    uvicorn_mod = importlib.import_module("uvicorn")
    port = int(os.getenv("PORT", "8016"))
    uvicorn_mod.run(app, host="0.0.0.0", port=port)
