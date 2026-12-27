#!/usr/bin/env python3
"""Convert exported VladAI teacher JSONL into the plain-text corpus used by train.py.

By default, only human-verified rows are included. Use --include-unverified only
after manually reviewing the exported file; model consensus is not factual proof.
"""
import argparse
import json
from pathlib import Path


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("input", help="Exported teacher_dataset.jsonl")
    parser.add_argument("--output", default="model/teacher_corpus.txt")
    parser.add_argument("--include-unverified", action="store_true",
                        help="Include candidate rows that have not been human-verified")
    parser.add_argument("--min-score", type=int, default=55)
    args = parser.parse_args()

    source = Path(args.input)
    output = Path(args.output)
    if not source.is_file():
        parser.error(f"Input file not found: {source}")

    accepted = skipped = malformed = 0
    chunks = []
    with source.open("r", encoding="utf-8") as handle:
        for line in handle:
            if not line.strip():
                continue
            try:
                row = json.loads(line)
            except json.JSONDecodeError:
                malformed += 1
                continue
            question = str(row.get("question", "")).strip()
            answer = str(row.get("answer", "")).strip()
            verified = row.get("verified") is True
            score = int(row.get("quality_score", 0) or 0)
            if not question or not answer:
                skipped += 1
                continue
            if not verified and not args.include_unverified:
                skipped += 1
                continue
            if score < args.min_score:
                skipped += 1
                continue
            chunks.append(f"Ты: {question}\nVladAI: {answer}\n")
            accepted += 1

    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text("\n".join(chunks), encoding="utf-8")
    print(f"Accepted: {accepted}; skipped: {skipped}; malformed: {malformed}")
    print(f"Corpus: {output} ({output.stat().st_size} bytes)")
    if args.include_unverified:
        print("WARNING: unverified teacher answers were included. Review them before training.")
    elif accepted == 0:
        print("No human-verified examples found. Review and approve examples before training,")
        print("or explicitly pass --include-unverified after manual inspection.")


if __name__ == "__main__":
    main()
