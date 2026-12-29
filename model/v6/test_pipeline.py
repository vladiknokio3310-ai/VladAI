"""End-to-end CPU regression: tiny QAT train -> compare -> packed export."""
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]

class PipelineSmokeTest(unittest.TestCase):
    def test_train_compare_export(self):
        with tempfile.TemporaryDirectory() as td:
            d = Path(td)
            train = d / "train.txt"
            valid = d / "valid.txt"
            # Repeated natural-language-like text, deliberately larger than context.
            sample = ("VladAI учится предсказывать следующий токен. "
                      "This is a small language model training smoke test.\n") * 30
            train.write_text(sample, encoding="utf-8")
            valid.write_text(sample[::-1], encoding="utf-8")
            ck, tok = d / "model.pt", d / "tokenizer.json"
            def run(*args):
                subprocess.run([sys.executable, *map(str, args)], cwd=ROOT, check=True,
                               stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
            run("model/v6/train_qat.py", "--train", train, "--valid", valid,
                "--out", ck, "--tokenizer", tok, "--steps", "2",
                "--width", "16", "--heads", "4", "--layers", "1",
                "--length", "8", "--batch", "2", "--vocab-size", "256",
                "--dropout", "0", "--precision", "fp32", "--save-every", "1")
            self.assertTrue(ck.exists())
            run("model/v6/compare_quality.py", "--checkpoint", ck,
                "--tokenizer", tok, "--valid", valid, "--rounds", "1",
                "--batch", "1", "--out", d / "quality.json")
            run("model/v6/export.py", "--checkpoint", ck, "--tokenizer", tok,
                "--out", d / "vladlm2.bin")
            self.assertTrue((d / "quality.json").exists())
            self.assertEqual((d / "vladlm2.bin").read_bytes()[:4], b"VLM6")
            run("model/v6/verify_export.py", "--checkpoint", ck, "--tokenizer", tok, "--binary", d / "vladlm2.bin")
            self.assertGreater((d / "vladlm2.bin").stat().st_size, 64)

if __name__ == "__main__":
    unittest.main()
