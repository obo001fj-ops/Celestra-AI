import io
import os
import py_compile
import tempfile
import unittest
import wave
from pathlib import Path

# Isolate memory JSON writes to a temp directory during tests
_TMP_DIR = tempfile.TemporaryDirectory()
os.environ["CELESTRA_DATA_DIR"] = _TMP_DIR.name

import asyncio
from unittest.mock import patch

from celestra_voice_engine import celestra_v11_core as core  # noqa: E402
from celestra_voice_engine import celestra_v12_server as v12  # noqa: E402
from celestra_voice_engine import celestra_v14_server as v14  # noqa: E402
from celestra_voice_engine import celestra_webrtc_server as webrtc  # noqa: E402


class CelestraVoiceEngineTests(unittest.TestCase):
    def test_python_sources_compile_cleanly(self):
        root = Path(__file__).resolve().parent
        for py_file in [
            "celestra_v11_core.py",
            "celestra_v11_server.py",
            "celestra_v12_server.py",
            "celestra_v14_server.py",
            "celestra_webrtc_server.py",
        ]:
            py_compile.compile(str(root / py_file), doraise=True)

    def test_six_cores_and_multilingual_rhythm_detection(self):
        pidgin_state = core.brain.think("Abeg wetin dey happen today?", emotion_str="joking", laughter=True)
        self.assertEqual(pidgin_state.language, "Pidgin")
        self.assertEqual(pidgin_state.rhythm, "naija_slow_stretch")
        self.assertTrue(pidgin_state.should_laugh)
        self.assertEqual(len(pidgin_state.cores_results), 6)

        sad_state = core.brain.think("I feel really sad right now.", emotion_str="sad", laughter=True)
        self.assertEqual(sad_state.language, "English")
        self.assertFalse(sad_state.should_laugh)

        yoruba_state = core.brain.think("Bawo ni omo mi?", emotion_str="warm", laughter=False)
        self.assertEqual(yoruba_state.language, "Yoruba")
        self.assertEqual(yoruba_state.rhythm, "naija_slow_stretch")

    def test_american_melt_pidgin_and_teach_word_rules(self):
        core.teach_word("lagosian", "lah-goh-shahn")
        st_en = core.brain.think("Did you eat today?", language_hint="en-US", rhythm_hint="american_fast_melt")
        spoken_en = core.brain.prepare_spoken_text("Did you eat today?", st_en)
        self.assertIn("jooweet", spoken_en)

        st_pg = core.brain.think("Hello my lagosian friend, please eat!", language_hint="Pidgin")
        spoken_pg = core.brain.prepare_spoken_text("Hello my lagosian friend, please eat!", st_pg)
        self.assertIn("lah-goh-shahn", spoken_pg)
        self.assertIn("hafa", spoken_pg)
        self.assertIn("abeg", spoken_pg)
        self.assertIn("chop", spoken_pg)

    def test_synthesize_produces_valid_24khz_pcm_wav_and_face_frames(self):
        state = core.brain.think("Abeg how far, did you eat?", emotion_str="joking", laughter=True)
        wav_bytes = core.voice_engine.synthesize(
            "Abeg how far, did you eat?",
            state.emotion,
            state.language,
            True,
            state,
        )
        self.assertTrue(wav_bytes.startswith(b"RIFF"))
        with wave.open(io.BytesIO(wav_bytes), "rb") as wf:
            self.assertEqual(wf.getnchannels(), 1)
            self.assertEqual(wf.getsampwidth(), 2)
            self.assertEqual(wf.getframerate(), 24000)
            self.assertGreater(wf.getnframes(), 1000)
        self.assertGreater(len(core.voice_engine.last_face_frames), 1)
        self.assertGreater(core.voice_engine.last_duration, 0.5)

    def test_v12_latency_tracker_and_personality_prompt(self):
        self.assertIn("American Melt", v12.CELESTRA_PERSONALITY)
        self.assertIn("Pidgin is NOT broken English", v12.CELESTRA_PERSONALITY)

        tracker = v12.PipelineLatencyTracker()
        snap_opt = tracker.record(stt_ms=110.4, llm_ms=190.2, tts_ms=95.6, engine="test-optimal")
        self.assertEqual(snap_opt["status"], "optimal")
        self.assertEqual(snap_opt["stt_ms"], 110.4)
        self.assertEqual(snap_opt["llm_ms"], 190.2)
        self.assertEqual(snap_opt["tts_ms"], 95.6)

        snap_fair = tracker.record(stt_ms=250, llm_ms=420, tts_ms=210)
        self.assertEqual(snap_fair["status"], "fair")

        snap_slow = tracker.record(stt_ms=600, llm_ms=700, tts_ms=400)
        self.assertEqual(snap_slow["status"], "slow")

        v11_tracker = core.PipelineLatencyTracker()
        v11_snap = v11_tracker.record(stt_ms=80, llm_ms=45, tts_ms=60)
        self.assertEqual(v11_snap["status"], "optimal")

    def test_html_interfaces_contain_wave_visualizer_and_latency_overlay(self):
        for html in (core.TALKING_HEAD_HTML, webrtc.INDEX_HTML, v12.V12_HTML, v14.V14_HTML):
            self.assertIn('<canvas id="waveBgCanvas"', html)
            self.assertIn("AudioContext", html)
            self.assertIn("createMediaStreamSource", html)
            self.assertIn("createAnalyser", html)
            self.assertIn("getByteTimeDomainData", html)
            self.assertIn("getByteFrequencyData", html)
            self.assertIn("requestAnimationFrame", html)
            self.assertIn("getUserMedia", html)

            self.assertIn('id="latencyOverlay"', html)
            self.assertIn('id="sttLatencyVal"', html)
            self.assertIn('id="llmLatencyVal"', html)
            self.assertIn('id="ttsLatencyVal"', html)
            self.assertIn("/api/metrics/latency", html)

    def test_v14_eternal_database_evolution_and_synthesizer(self):
        with tempfile.TemporaryDirectory() as tmp:
            db = v14.EternalDatabase(Path(tmp) / "test_eternal.db")
            cid = db.save_conversation("user_1", "What is Pidgin?", "Pidgin is a real language.")
            self.assertTrue(len(cid) > 10)

            db.save_memory("user_1", "User prefers concise replies", category="preference", importance=0.4)
            db.save_memory("user_1", "User speaks Pidgin and Yoruba", category="language", importance=0.9)
            memories = db.get_memories("user_1")
            self.assertEqual(len(memories), 2)
            self.assertEqual(memories[0]["category"], "language")

            db.add_feedback(cid, 5, "Great rhythm")
            evo = v14.EternalEvolution(db)
            evo.learn_from_feedback(5, "Clear and warm")
            evo.learn_from_feedback(5, "Clear and warm")
            evo.learn_from_feedback(1, "Avoid long intros")
            lessons = db.get_lessons()
            self.assertEqual(len(lessons), 2)
            maintain = next(item for item in lessons if "Maintain" in item["lesson"])
            self.assertEqual(maintain["repetitions"], 2)
            self.assertAlmostEqual(maintain["confidence"], 0.70, places=2)

            evo.record_experiment("rhythm_ab_test", 0.92, {"winner": "naija_slow_stretch"})
            proposals = evo.propose_improvement()
            self.assertFalse(proposals["automatic_code_changes"])
            self.assertEqual(evo.status()["statistics"]["conversations"], 1)
            self.assertEqual(evo.status()["statistics"]["experiments"], 1)

            deleted = db.delete_memories("user_1")
            self.assertEqual(deleted, 2)
            self.assertEqual(db.get_memories("user_1"), [])

            sim = v14.ResponseSynthesizer.similarity("Abeg wetin dey happen", "Wetin dey happen today")
            self.assertGreater(sim, 0.4)
            conf = v14.ResponseSynthesizer.confidence([
                {"success": True, "answer": "Lagos is in Nigeria"},
                {"success": True, "answer": "Lagos is in western Nigeria"},
            ])
            self.assertGreater(conf, 0.5)
            prompt = v14.ResponseSynthesizer.build_prompt([
                {"success": True, "name": "BrainA", "answer": "Answer A"},
                {"success": False, "name": "BrainB", "answer": ""},
            ])
            self.assertIn("MODEL: BrainA", prompt)
            self.assertNotIn("BrainB", prompt)

    def test_v14_multibrain_chat_and_voice_local_fallback(self):
        with tempfile.TemporaryDirectory() as tmp:
            db = v14.EternalDatabase(Path(tmp) / "test_chat.db")
            providers = [
                {"name": "Brain1", "base_url": "https://example.test/v1", "api_key": "test", "model": "m1"},
                {"name": "Brain2", "base_url": "https://example.test/v1", "api_key": "test", "model": "m2"},
            ]
            brain = v14.AIBrain(providers=providers)
            tracker = v14.PipelineLatencyTracker()
            intel = v14.CelestraIntelligence(db=db, brain=brain, latency_tracker=tracker)

            def fake_request_model(provider, messages):
                if len(messages) == 2 and "SYNTHESIS" not in messages[1]["content"] and "MODEL RESPONSES" not in messages[1]["content"]:
                    return f"Response from {provider['name']} about Lagos weather today."
                return "Lagos is sunny and warm today with a gentle coastal breeze."

            with patch.object(brain, "request_model", side_effect=fake_request_model):
                res = asyncio.run(intel.chat("How is Lagos weather?", user_id="u42"))

            self.assertEqual(res["model_count"], 2)
            self.assertEqual(res["model_failures"], 0)
            self.assertIn("Lagos is sunny", res["answer"])
            self.assertEqual(db.statistics()["conversations"], 1)
            self.assertIsNotNone(tracker.snapshot()["llm_ms"])

            voice = v14.VoiceEngine(stt_url="", tts_url="", latency_tracker=tracker)
            spoken = asyncio.run(voice.speak("Abeg how far?", language="Pidgin", laughter=True))
            self.assertTrue(spoken["audio"].startswith(b"RIFF"))
            self.assertEqual(spoken["media_type"], "audio/wav")
            self.assertEqual(spoken["rhythm"], "naija_slow_stretch")
            self.assertIsNotNone(tracker.snapshot()["tts_ms"])


if __name__ == "__main__":
    unittest.main()
