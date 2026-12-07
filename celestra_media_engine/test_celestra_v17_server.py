import base64
import json
import py_compile
import re
import tempfile
import unittest
from pathlib import Path
from types import SimpleNamespace

from celestra_media_engine.celestra_v17_server import (
    INDEX_HTML,
    CelestraV17FluxEngine,
    MediaV17Error,
    V17StoreConfig,
    build_negative,
    enhance_prompt_like_meta_ai,
)


class _FakeFluxHttp:
    def __init__(self, handler):
        self.handler = handler
        self.calls = []

    def get(self, url, timeout=120, headers=None):
        idx = len(self.calls)
        self.calls.append((url, timeout, headers))
        return self.handler(idx, url, timeout, headers)


class CelestraV17FluxServerTests(unittest.TestCase):
    def test_module_compiles_cleanly(self):
        root = Path(__file__).resolve().parent
        py_compile.compile(str(root / "__init__.py"), doraise=True)
        py_compile.compile(str(root / "celestra_v17_server.py"), doraise=True)

    def test_enhance_prompt_like_meta_ai_preserves_user_idea_and_applies_quality_and_meta_boost(self):
        high = enhance_prompt_like_meta_ai("California coastal highway at golden hour", quality="high")
        self.assertTrue(high.startswith("California coastal highway at golden hour,"))
        self.assertIn("8k", high)

        ultra = enhance_prompt_like_meta_ai("Meta AI as human scientist in futuristic lab", quality="ultra")
        self.assertIn("16k", ultra)
        self.assertIn("glowing blue Meta infinity logo", ultra)

        normal = enhance_prompt_like_meta_ai("simple mountain sketch", quality="normal")
        self.assertIn("good quality", normal)

        with self.assertRaises(MediaV17Error) as empty_err:
            enhance_prompt_like_meta_ai("   ")
        self.assertEqual(empty_err.exception.status_code, 400)

        neg = build_negative()
        self.assertIn("blurry", neg)
        self.assertIn("watermark", neg)

    def test_generate_image_flux_retries_across_cascade_and_caches_result(self):
        jpeg_payload = b"\xff\xd8\xff\xe0" + (b"\x44" * 9000)

        with tempfile.TemporaryDirectory() as tmp:
            cfg = V17StoreConfig.from_env(tmp)
            cfg.min_queue_interval_sec = 0.0

            def fake_get(idx, url, timeout, headers):
                if idx == 0:
                    # First engine busy (503) -> triggers attempt 2
                    return SimpleNamespace(status_code=503, content=b"busy")
                return SimpleNamespace(status_code=200, content=jpeg_payload)

            client = _FakeFluxHttp(fake_get)
            engine = CelestraV17FluxEngine(config=cfg, http_client=client, sleep_fn=lambda _: None)

            res = engine.generate_image_flux("neon robot portrait", width=1024, height=1024, quality="high", seed=42)
            self.assertTrue(res["success"])
            self.assertEqual(len(client.calls), 2)
            self.assertIn("model=flux", client.calls[0][0])
            self.assertIn("Attempt 2", res["source"])
            self.assertEqual(res["seed"], 42)
            self.assertEqual(base64.b64decode(res["image_base64"]), jpeg_payload)

            # Second identical call serves from SHA-256 disk cache without hitting network
            cached = engine.generate_image_flux("neon robot portrait", width=1024, height=1024, quality="high", seed=42)
            self.assertTrue(cached["success"])
            self.assertEqual(len(client.calls), 2)
            self.assertIn("cache", cached["source"].lower())

    def test_generate_image_flux_returns_clean_retryable_failure_when_all_engines_busy(self):
        with tempfile.TemporaryDirectory() as tmp:
            cfg = V17StoreConfig.from_env(tmp)
            cfg.min_queue_interval_sec = 0.0
            client = _FakeFluxHttp(lambda idx, url, t, h: SimpleNamespace(status_code=429, content=b"rate limited"))
            engine = CelestraV17FluxEngine(config=cfg, http_client=client, sleep_fn=lambda _: None)

            res = engine.generate_image_flux("ocean sunset", seed=99)
            self.assertFalse(res["success"])
            self.assertEqual(len(client.calls), 3)
            self.assertIn("retry", res["error"].lower())

    def test_generate_video_flux_creates_4_keyframes_and_motion_output(self):
        png_frame = b"\x89PNG\r\n\x1a\n" + (b"\x22" * 200)
        seen = []

        def fake_kf(prompt_text: str, idx: int) -> bytes:
            seen.append((idx, prompt_text))
            return png_frame

        with tempfile.TemporaryDirectory() as tmp:
            cfg = V17StoreConfig.from_env(tmp)
            cfg.min_queue_interval_sec = 0.0
            engine = CelestraV17FluxEngine(config=cfg)

            vid = engine.generate_video_flux(
                prompt="futuristic city traffic at night",
                duration=2,
                fps=4,
                quality="ultra",
                frame_generator=fake_kf,
            )
            self.assertTrue(vid["success"])
            self.assertEqual(vid["keyframe_count"], 4)
            self.assertEqual(vid["frames"], 8)
            self.assertEqual(len(seen), 4)
            self.assertTrue(vid["mime_type"] in ("video/mp4", "image/gif"))
            self.assertGreater(len(base64.b64decode(vid["video_base64"])), 32)

            items = json.loads(cfg.history_path.read_text(encoding="utf-8"))
            self.assertEqual(len(items), 1)
            self.assertEqual(items[0]["type"], "video")

    def test_v17_has_no_voice_or_chat_routes_and_uses_safe_dom_ui(self):
        src = (Path(__file__).resolve().parent / "celestra_v17_server.py").read_text(encoding="utf-8")
        self.assertIsNone(re.search(r"@api\.(get|post|websocket)\([^\)]*(voice|tts|stt|chat|conversation)", src))
        self.assertNotIn(".innerHTML", INDEX_HTML)
        self.assertIn("createElement", INDEX_HTML)
        self.assertIn("Make It Better", INDEX_HTML)
        self.assertIn("Variation", INDEX_HTML)


if __name__ == "__main__":
    unittest.main()
