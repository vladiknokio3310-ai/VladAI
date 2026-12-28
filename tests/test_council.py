import base64
import sys
import unittest
from pathlib import Path
from unittest.mock import patch
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "council"))
import edits

class ProposalTests(unittest.TestCase):
    def setUp(self):
        edits.PENDING.clear()
        self.path = "model/v2/train.py"
        self.plan = {"edits":[{"path":self.path,"old":"hello","new":"world"}]}
        self.obj = {"type":"file","encoding":"base64","sha":"abc",
                    "content":base64.b64encode(b"hello\\n").decode()}

    def test_preview_and_apply(self):
        with patch.object(edits, "api", side_effect=[self.obj, self.obj,
                {"object":{"sha":"head"}}, {}, {}, {"html_url":"https://example.com/pr"}]) as api:
            p = edits.prepare(self.plan)
            self.assertIn("-hello", p["diff"])
            self.assertIn("+world", p["diff"])
            result = edits.apply(p["id"])
            self.assertEqual(result["url"], "https://example.com/pr")
            self.assertTrue(result["branch"].startswith("council/proposal-"))
            self.assertEqual(api.call_count, 6)
            with self.assertRaises(ValueError):
                edits.apply(p["id"])

    def test_disallowed_path(self):
        self.plan["edits"][0]["path"] = "../secret"
        with self.assertRaises(ValueError):
            edits.prepare(self.plan)

    def test_changed_main(self):
        with patch.object(edits, "api", side_effect=[self.obj, {"sha":"changed"}]):
            p = edits.prepare(self.plan)
            with self.assertRaisesRegex(ValueError, "Main changed"):
                edits.apply(p["id"])

    def test_ambiguous_match(self):
        obj = dict(self.obj, content=base64.b64encode(b"hello hello").decode())
        with patch.object(edits, "api", return_value=obj):
            with self.assertRaisesRegex(ValueError, "exactly once"):
                edits.prepare(self.plan)

if __name__ == "__main__":
    unittest.main()
