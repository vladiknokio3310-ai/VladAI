"""Fail-fast checks for the tiny bootstrap train/validation corpus."""
import argparse
from pathlib import Path

def paragraphs(path):
    text = Path(path).read_text(encoding="utf-8")
    rows = [part.strip() for part in text.split("\n\n") if part.strip()]
    if not text.strip():
        raise ValueError(f"{path}: file is empty")
    if len(rows) != len(set(rows)):
        raise ValueError(f"{path}: duplicate examples inside split")
    return text, rows

def main():
    p = argparse.ArgumentParser()
    p.add_argument("--train", default="model/v2/data/train.txt")
    p.add_argument("--valid", default="model/v2/data/valid.txt")
    p.add_argument("--context", type=int, default=128)
    a = p.parse_args()
    train_text, train = paragraphs(a.train)
    valid_text, valid = paragraphs(a.valid)
    overlap = set(train) & set(valid)
    if overlap:
        raise ValueError(f"data leakage: {len(overlap)} exact examples appear in both splits")
    if len(train) < 20 or len(valid) < 10:
        raise ValueError("need at least 20 train and 10 validation examples")
    # UTF-8 bytes are the base vocabulary units; require enough material for many
    # non-identical context windows rather than silently training on a tiny file.
    train_bytes = len(train_text.encode("utf-8"))
    valid_bytes = len(valid_text.encode("utf-8"))
    if train_bytes < a.context * 8 or valid_bytes < a.context * 2:
        raise ValueError("train/validation corpora are too small for the configured context")
    for label, rows in (("train", train), ("valid", valid)):
        for i, row in enumerate(rows, 1):
            if "Ты:" not in row or "VladAI:" not in row:
                raise ValueError(f"{label} example {i} must contain both Ты: and VladAI: turns")
    print(
        f"PASS: train={len(train)} examples/{train_bytes} UTF-8 bytes; "
        f"valid={len(valid)} examples/{valid_bytes} UTF-8 bytes; "
        "zero exact-example leakage"
    )

if __name__ == "__main__":
    main()
