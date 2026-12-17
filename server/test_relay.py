import os
import base64
import unittest
import json
from pathlib import Path
from unittest.mock import patch, AsyncMock, MagicMock
from fastapi.testclient import TestClient

with patch.dict(os.environ, OPENAI_API_KEY="test", LIPQRA_TOKEN="x"*32):
    import relay


class RelayTest(unittest.TestCase):
    def setUp(self):
        self.client = TestClient(relay.app)
        self.headers = {"Authorization": "Bearer " + "x"*32}
        self.clip = dict(language="ca-ES", pcm=base64.b64encode(bytes(144000)).decode(), frames=["/9j/2Q=="])

    def post(self):
        return self.client.post("/caption", headers=self.headers, json=self.clip)

    def test_languages(self):
        path = Path(__file__).resolve().parents[1] / "app/src/main/assets/labels.txt"
        rows = [line.split("|") for line in path.read_text(encoding="utf-8").splitlines()]
        self.assertEqual(len(rows), 10)
        self.assertEqual([r[0] for r in rows], relay.languages)
        self.assertTrue(all(len(r) == 20 and all(r) for r in rows))

    def test_denied(self):
        self.headers = {}
        self.assertEqual(self.post().status_code, 401)

    def test_bad_image(self):
        self.clip["frames"] = ["invalid"]
        self.assertEqual(self.post().status_code, 400)

    def test_bad_audio(self):
        self.clip["pcm"] = "AA=="
        self.assertEqual(self.post().status_code, 400)

    def test_limit(self):
        self.clip["frames"] = ["a"*900001]
        self.assertEqual(self.post().status_code, 413)

    def test_no_guess_on_failure(self):
        with patch.object(relay, "infer", side_effect=TimeoutError()):
            self.assertEqual(self.post().status_code, 502)

    def test_conversation(self):
        ws = MagicMock()
        ws.send = AsyncMock()
        ws.__aiter__.return_value = [json.dumps({"type": "response.done", "response": {"status": "completed",
            "output": [{"content": [{"type": "output_text", "text": "Via quatre"}]}]}})]
        with patch.object(relay, "connect") as conn:
            conn.return_value.__aenter__.return_value = ws
            self.assertEqual(self.post().json(), {"caption": "Via quatre"})
            calls = [json.loads(c.args[0]) for c in ws.send.call_args_list]
            self.assertIn("ca-ES", calls[0]["session"]["instructions"])
            self.assertEqual(calls[1]["audio"], self.clip["pcm"])
            self.assertEqual(calls[3]["item"]["content"][0]["type"], "input_image")
