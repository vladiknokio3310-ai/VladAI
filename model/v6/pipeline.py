"""End-to-end VLM6 training from a UTF-8 corpus. Run from repository root."""
import argparse
import hashlib
import json
from pathlib import Path
import subprocess
import sys


def prepare(source, directory):
    directory.mkdir(parents=True, exist_ok=True)
    train = directory / "train.txt"
    valid = directory / "valid.txt"
    manifest = directory / "split.json"
    digest = hashlib.sha256(source.read_bytes()).hexdigest()
    if manifest.exists():
        info = json.loads(manifest.read_text(encoding="utf-8"))
        if info["source_sha256"] != digest or not train.exists() or not valid.exists():
            raise SystemExit("Corpus changed or split missing; use a new --work directory")
        for path in (train, valid):
            if hashlib.sha256(path.read_bytes()).hexdigest() != info[path.name]:
                raise SystemExit("Split changed; use a new --work directory")
        return train, valid
    # Stable content-based split: duplicate lines cannot leak into validation.
    seen = set()
    counts = [0, 0]
    with source.open(encoding="utf-8") as src, train.open("w", encoding="utf-8") as tr, valid.open("w", encoding="utf-8") as va:
        for line in src:
            line = line.strip()
            if not line:
                continue
            key = hashlib.sha256(line.encode("utf-8")).digest()
            if key in seen:
                continue
            seen.add(key)
            is_valid = int.from_bytes(key[:4], "big") % 20 == 0
            (va if is_valid else tr).write(line + "\n")
            counts[int(is_valid)] += 1
    if min(counts) == 0:
        train.unlink()
        valid.unlink()
        raise SystemExit("Need more distinct nonempty lines in corpus")
    info = {"source_sha256": digest, "train_lines": counts[0], "valid_lines": counts[1]}
    for path in (train, valid):
        info[path.name] = hashlib.sha256(path.read_bytes()).hexdigest()
    manifest.write_text(json.dumps(info, indent=2), encoding="utf-8")
    return train, valid


def run(*args):
    subprocess.run([sys.executable, *map(str, args)], check=True)


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--corpus", required=True, type=Path, help="UTF-8 text, one document per line")
    p.add_argument("--work", type=Path, default=Path("runs/vlm6"))
    p.add_argument("--steps", type=int, default=5000)
    p.add_argument("--width", type=int, default=192)
    p.add_argument("--heads", type=int, default=6)
    p.add_argument("--layers", type=int, default=6)
    p.add_argument("--length", type=int, default=256)
    p.add_argument("--batch", type=int, default=16)
    p.add_argument("--accumulation", type=int, default=1)
    p.add_argument("--vocab-size", type=int, default=2048)
    p.add_argument("--resume", action="store_true")
    a = p.parse_args()
    train, valid = prepare(a.corpus, a.work)
    ck = a.work / "model.pt"
    tok = a.work / "tokenizer.json"
    if not a.resume and (ck.exists() or ck.with_suffix(".last.pt").exists()):
        raise SystemExit("Existing checkpoint: use --resume or a new --work")
    args = ["model/v6/train_qat.py", "--train", train, "--valid", valid,
            "--out", ck, "--tokenizer", tok, "--steps", a.steps,
            "--width", a.width, "--heads", a.heads, "--layers", a.layers,
            "--length", a.length, "--batch", a.batch, "--accumulation", a.accumulation,
            "--vocab-size", a.vocab_size]
    if a.resume:
        args.append("--resume")
    run(*args)
    if not ck.exists():
        raise SystemExit("Training did not produce a best checkpoint")
    run("model/v6/compare_quality.py", "--checkpoint", ck, "--tokenizer", tok,
        "--valid", valid, "--out", a.work / "quality.json")
    run("model/v6/export.py", "--checkpoint", ck, "--tokenizer", tok,
        "--out", a.work / "vladlm2.bin")
    print("Finished. Packed model:", a.work / "vladlm2.bin")


if __name__ == "__main__":
    main()
