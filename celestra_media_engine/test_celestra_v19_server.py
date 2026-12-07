import base64
import json
import py_compile
import re
import tempfile
import unittest
from pathlib import Path
from types import SimpleNamespace

from celestra_media_engine.celestra_v19_server import (
    INDEX_HTML,
    CelestraV19Engine,
    MediaV19Error,
    V19StoreConfig,
    build_negative,
    enhance_prompt,
)


class _FakeV19Http:
    def __init__(self, handler):
        self.handler = handler
        self.calls = []

    def get(self, url, timeout=120, headers=None):
        idx = len(self.calls)
        self.calls.append((url, timeout, headers))
        return self.handler(idx, url, timeout, headers)


class CelestraV19ServerTests(unittest.TestCase):
    def test_module_compiles_cleanly(self):
        root = Path(__file__).resolve().parent
        py_compile.compile(str(root / "__init__.py"), doraise=True)
        py_compile.compile(str(root / "celestra_v19_server.py"), doraise=True)

    def test_carries_forward_legacy_history_without_termination(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            legacy_file = root / "celestra_v17_history.json"
            legacy_entries = [
                {"id": "flux_img_1", "type": "image", "prompt": "sunset harbor"},
                {"id": "flux_vid_2", "type": "video", "prompt": "city timelapse"},
            ]
            legacy_file.write_text(json.dumps(legacy_entries), encoding="utf-8")

            cfg = V19StoreConfig.from_env(root)
            cfg.min_queue_interval_sec = 0.0
            engine = CelestraV19Engine(config=cfg)

            self.assertEqual(engine.history.carried_from, "celestra_v17_history.json")
            self.assertEqual(engine.history.count(), 2)
            self.assertTrue(cfg.history_path.exists())
            self.assertTrue(legacy_file.exists())

    def test_character_face_lock_and_enhance_prompt_tiers(self):
        with tempfile.TemporaryDirectory() as tmp:
            cfg = V19StoreConfig.from_env(tmp)
            cfg.min_queue_interval_sec = 0.0
            engine = CelestraV19Engine(config=cfg)

            seed_a = engine.face_locks.get_face_seed("Celestra")
            seed_b = engine.face_locks.get_face_seed("  celestra ")
            seed_other = engine.face_locks.get_face_seed("Zara")
            self.assertIsNotNone(seed_a)
            self.assertEqual(seed_a, seed_b)
            self.assertNotEqual(seed_a, seed_other)

            p_4k = enhance_prompt("neon cafe portrait", quality="4k", character="Celestra")
            self.assertIn("consistent face and appearance of Celestra", p_4k)
            self.assertIn("4k uhd", p_4k)
            self.assertIn("neon cafe portrait", p_4k)

            p_ultra = enhance_prompt("futuristic robot helper", quality="ultra")
            self.assertIn("16k uhd", p_ultra)
            self.assertIn("glowing neural circuitry", p_ultra)

            p_normal = enhance_prompt("simple sketch", quality="normal")
            self.assertIn("good quality", p_normal)

            with self.assertRaises(MediaV19Error):
                enhance_prompt("   ")
            self.assertIn("watermark", build_negative())

    def test_four_engine_cascade_recovers_from_429_without_exposing_429_error(self):
        jpeg_payload = b"\xff\xd8\xff\xe0" + (b"\x55" * 9000)

        with tempfile.TemporaryDirectory() as tmp:
            cfg = V19StoreConfig.from_env(tmp)
            cfg.min_queue_interval_sec = 0.0

            def fake_get(idx, url, timeout, headers):
                if idx < 2:
                    return SimpleNamespace(status_code=429, content=b"Too Many Requests")
                return SimpleNamespace(status_code=200, content=jpeg_payload)

            client = _FakeV19Http(fake_get)
            engine = CelestraV19Engine(config=cfg, http_client=client, sleep_fn=lambda _: None)

            res = engine.generate_image(
                prompt="cyberpunk neon rain street",
                character="Celestra",
                quality="4k",
            )
            self.assertTrue(res["success"])
            self.assertEqual(len(client.calls), 3)
            self.assertEqual(res["character"], "Celestra")
            self.assertEqual(base64.b64decode(res["image_base64"]), jpeg_payload)

            # All busy across both passes never leaks raw 429 status text
            busy_client = _FakeV19Http(lambda idx, u, t, h: SimpleNamespace(status_code=429, content=b"429"))
            busy_engine = CelestraV19Engine(config=cfg, http_client=busy_client, sleep_fn=lambda _: None)
            busy_res = busy_engine.generate_image("storm clouds", seed=77, use_cache=False)
            self.assertFalse(busy_res["success"])
            self.assertEqual(len(busy_client.calls), 8)
            self.assertNotIn("429", busy_res["error"])
            self.assertIn("retry", busy_res["error"].lower())

    def test_generate_video_uses_6_keyframes_and_consistent_face_lock_seed(self):
        png_frame = b"\x89PNG\r\n\x1a\n" + (b"\x33" * 200)
        captured = []

        def fake_kf(prompt_text: str, idx: int, kf_seed: int) -> bytes:
            captured.append((idx, kf_seed, prompt_text))
            return png_frame

        with tempfile.TemporaryDirectory() as tmp:
            cfg = V19StoreConfig.from_env(tmp)
            cfg.min_queue_interval_sec = 0.0
            engine = CelestraV19Engine(config=cfg)

            vid = engine.generate_video(
                prompt="character walking through glowing bamboo forest",
                duration=2,
                fps=6,
                quality="ultra",
                character="Celestra",
                frame_generator=fake_kf,
            )
            self.assertTrue(vid["success"])
            self.assertEqual(vid["keyframe_count"], 6)
            self.assertEqual(vid["frames"], 12)
            self.assertEqual(len(captured), 6)
            # Locked character keeps exact same seed across all 6 keyframes
            self.assertEqual(len({item[1] for item in captured}), 1)
            self.assertTrue(vid["mime_type"] in ("video/mp4", "image/gif"))
            self.assertGreater(len(base64.b64decode(vid["video_base64"])), 32)

    def test_v19_has_no_voice_or_chat_routes_and_safe_dom_ui(self):
        src = (Path(__file__).resolve().parent / "celestra_v19_server.py").read_text(encoding="utf-8")
        self.assertIsNone(re.search(r"@api\.(get|post|websocket)\([^\)]*(voice|tts|stt|chat|conversation)", src))
        self.assertNotIn(".innerHTML", INDEX_HTML)
        self.assertIn("createElement", INDEX_HTML)
        self.assertIn("charName", INDEX_HTML)
        self.assertIn("Make It Better", INDEX_HTML)


if __name__ == "__main__":
    unittest.main()
