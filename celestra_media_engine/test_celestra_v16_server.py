import base64
import json
import py_compile
import re
import tempfile
import unittest
from pathlib import Path
from types import SimpleNamespace

from celestra_media_engine.celestra_v16_server import (
    INDEX_HTML,
    CelestraMediaEngine,
    MediaServiceError,
    MediaStoreConfig,
    build_negative,
    build_prompt,
)


class _FakeHttpClient:
    def __init__(self, post_fn=None, get_fn=None):
        self._post_fn = post_fn
        self._get_fn = get_fn
        self.post_calls = []
        self.get_calls = []

    def post(self, url, json=None, timeout=45):
        self.post_calls.append((url, json, timeout))
        if self._post_fn:
            return self._post_fn(url, json, timeout)
        return SimpleNamespace(status_code=500, json=lambda: {})

    def get(self, url, timeout=45):
        self.get_calls.append((url, timeout))
        if self._get_fn:
            return self._get_fn(url, timeout)
        return SimpleNamespace(status_code=500, content=b"", headers={})


class CelestraV16MediaServerTests(unittest.TestCase):
    def test_module_compiles_cleanly(self):
        root = Path(__file__).resolve().parent
        py_compile.compile(str(root / "__init__.py"), doraise=True)
        py_compile.compile(str(root / "celestra_v16_server.py"), doraise=True)

    def test_build_prompt_preserves_user_words_and_validates(self):
        styled = build_prompt("futuristic Lagos floating skyline at sunset", style="cyberpunk", enhance=True)
        self.assertIn("futuristic Lagos floating skyline at sunset", styled)
        self.assertIn("neon reflections", styled)

        raw = build_prompt("keep exact words only", style="cyberpunk", enhance=False)
        self.assertEqual(raw, "keep exact words only")

        with self.assertRaises(MediaServiceError) as empty_ctx:
            build_prompt("   ")
        self.assertEqual(empty_ctx.exception.status_code, 400)

        with self.assertRaises(MediaServiceError) as long_ctx:
            build_prompt("a" * 2001)
        self.assertEqual(long_ctx.exception.status_code, 400)

        neg = build_negative("extra smoke")
        self.assertIn("blurry", neg)
        self.assertIn("extra smoke", neg)

    def test_generate_image_prefers_valid_local_sd_and_falls_back_with_cache(self):
        png_bytes = b"\x89PNG\r\n\x1a\n" + (b"\x42" * 64)
        fake_b64 = base64.b64encode(png_bytes).decode("ascii")

        with tempfile.TemporaryDirectory() as tmp:
            # 1. Valid local SD succeeds
            sd_cfg = MediaStoreConfig.from_env(tmp)
            sd_cfg.sd_url = "http://127.0.0.1:7860"
            sd_client = _FakeHttpClient(
                post_fn=lambda url, payload, timeout: SimpleNamespace(
                    status_code=200,
                    json=lambda: {"images": [f"data:image/png;base64,{fake_b64}"]},
                )
            )
            engine = CelestraMediaEngine(config=sd_cfg, http_client=sd_client)
            res = engine.generate_image("neon waterfall", style="cinematic", seed=7)
            self.assertEqual(res["provider"], "local_sd")
            self.assertEqual(res["mime_type"], "image/png")
            self.assertEqual(len(sd_client.post_calls), 1)
            self.assertEqual(len(sd_client.get_calls), 0)

            # 2. Second identical call hits disk cache (no extra network call)
            cached_res = engine.generate_image("neon waterfall", style="cinematic", seed=7)
            self.assertEqual(cached_res["provider"], "cache")
            self.assertEqual(len(sd_client.post_calls), 1)

        with tempfile.TemporaryDirectory() as tmp2:
            # 3. Non-HTTP SD_URL is ignored safely; Pollinations fallback runs and caches
            fallback_cfg = MediaStoreConfig.from_env(tmp2)
            fallback_cfg.sd_url = "file:///etc/passwd"
            jpeg_bytes = b"\xff\xd8\xff\xe0" + (b"\x11" * 64)
            fb_client = _FakeHttpClient(
                get_fn=lambda url, timeout: SimpleNamespace(
                    status_code=200,
                    content=jpeg_bytes,
                    headers={"Content-Type": "image/jpeg"},
                )
            )
            fb_engine = CelestraMediaEngine(config=fallback_cfg, http_client=fb_client)
            fb_res = fb_engine.generate_image("calm mountain river", style="photorealistic")
            self.assertEqual(fb_res["provider"], "pollinations")
            self.assertEqual(len(fb_client.post_calls), 0)
            self.assertEqual(len(fb_client.get_calls), 1)

            # 4. Upstream 429 raises clean MediaServiceError(429)
            rate_limit_client = _FakeHttpClient(
                get_fn=lambda url, timeout: SimpleNamespace(status_code=429, content=b"", headers={})
            )
            rl_engine = CelestraMediaEngine(config=fallback_cfg, http_client=rate_limit_client)
            with self.assertRaises(MediaServiceError) as rl_ctx:
                rl_engine.generate_image("unique rate limit test", use_cache=False)
            self.assertEqual(rl_ctx.exception.status_code, 429)

    def test_generate_video_creates_4_keyframes_motion_clip_and_tracks_feedback(self):
        png_bytes = b"\x89PNG\r\n\x1a\n" + (b"\x55" * 80)
        seen_phases = []

        def fake_frame_gen(phase_prompt: str, idx: int) -> bytes:
            seen_phases.append((idx, phase_prompt))
            return png_bytes

        with tempfile.TemporaryDirectory() as tmp:
            cfg = MediaStoreConfig.from_env(tmp)
            engine = CelestraMediaEngine(config=cfg)
            vid = engine.generate_video(
                prompt="ocean cliffs at dawn",
                style="cinematic",
                duration=2,
                fps=4,
                frame_generator=fake_frame_gen,
            )

            self.assertEqual(vid["kind"], "video")
            self.assertEqual(vid["keyframe_count"], 4)
            self.assertEqual(len(vid["keyframe_urls"]), 4)
            self.assertEqual(len(seen_phases), 4)
            self.assertTrue(Path(vid["file_path"]).exists())
            self.assertGreater(vid["bytes_size"], 32)
            self.assertTrue(vid["mime_type"] in ("video/mp4", "image/gif"))

            # Satisfaction feedback updates item and history stats
            fb = engine.history.record_feedback(
                item_id=vid["id"],
                score=4.5,
                liked=True,
                comment="Crisp motion!",
            )
            self.assertEqual(fb["item_id"], vid["id"])
            updated_item = engine.history.get_item(vid["id"])
            self.assertEqual(updated_item["satisfaction_score"], 4.5)
            self.assertTrue(updated_item["liked"])

            stats = engine.history.stats()
            self.assertEqual(stats["video_count"], 1)
            self.assertEqual(stats["image_count"], 4)
            self.assertEqual(stats["average_satisfaction"], 4.5)

            # History rejects path traversal / invalid IDs
            self.assertIsNone(engine.history.get_item("../secrets"))
            with self.assertRaises(MediaServiceError) as not_found:
                engine.history.record_feedback("missing_id_123", score=5.0, liked=True)
            self.assertEqual(not_found.exception.status_code, 404)

            history_json = json.loads(cfg.history_path.read_text(encoding="utf-8"))
            self.assertEqual(len(history_json["items"]), 5)

    def test_pure_media_engine_has_no_voice_or_chat_routes_and_safe_html(self):
        server_src = (Path(__file__).resolve().parent / "celestra_v16_server.py").read_text(encoding="utf-8")
        # Ensure pure v16 routes only serve media, status, history, and feedback
        self.assertIsNone(re.search(r"@api\.(get|post|websocket)\([^\)]*(voice|tts|stt|chat|conversation)", server_src))
        # Ensure INDEX_HTML uses safe DOM manipulation without innerHTML
        self.assertNotIn(".innerHTML", INDEX_HTML)
        self.assertIn("textContent", INDEX_HTML)


if __name__ == "__main__":
    unittest.main()
