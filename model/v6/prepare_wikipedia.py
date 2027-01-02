"""Build a bounded Russian/English Wikipedia corpus. Run in Colab or locally.
Requires: pip install datasets
Wikipedia text is CC BY-SA; retain attribution and review dataset terms.
"""
import argparse
import hashlib
import json
import re
from pathlib import Path
import time
import urllib.parse
import urllib.request

def rows(lang):
    offset = 0
    while True:
        params = urllib.parse.urlencode(dict(dataset="wikimedia/wikipedia",
            config="20231101." + lang, split="train", offset=offset, length=100))
        url = "https://datasets-server.huggingface.co/rows?" + params
        for attempt in range(8):
            try:
                req = urllib.request.Request(url, headers={"User-Agent": "VladAI-corpus/1.0"})
                with urllib.request.urlopen(req, timeout=90) as response:
                    page = json.load(response)
                break
            except Exception:
                if attempt == 7:
                    raise
                delay = min(60, 2 ** attempt)
                retry_after = getattr(__import__('sys').exc_info()[1], 'headers', None)
                if retry_after:
                    try:
                        delay = min(120, max(delay, int(retry_after.get('Retry-After', 0))))
                    except (ValueError, TypeError):
                        pass
                time.sleep(delay)
        items = page.get("rows", [])
        if not items:
            return
        for item in items:
            yield item["row"]
        offset += len(items)
        if offset >= page.get("num_rows_total", offset + 1):
            return


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--out", required=True)
    p.add_argument("--chars", type=int, default=20_000_000, help="target characters per language")
    p.add_argument("--languages", nargs="+", choices=["ru", "en"], default=["ru", "en"])
    a = p.parse_args()
    if a.chars < 1000:
        p.error("--chars must be at least 1000")
    out = Path(a.out)
    out.mkdir(parents=True, exist_ok=True)
    if any((out / n).exists() for n in ["train.txt", "valid.txt", "sources.jsonl"]):
        raise SystemExit("Output already exists; choose a new directory")
    seen = set()
    postings = {}
    signatures = []
    def duplicate(text):
        words = re.findall(r"\w+", text.lower())
        if len(words) < 40:
            return False
        grams = {hashlib.blake2b(" ".join(words[i:i+5]).encode(), digest_size=8).digest()
                 for i in range(0, len(words)-4, 8)}
        candidates = set()
        for gram in grams:
            candidates.update(postings.get(gram, ()))
        for idx in candidates:
            other = signatures[idx]
            if len(grams & other) / max(1, len(grams | other)) >= 0.85:
                return True
        idx = len(signatures)
        signatures.append(grams)
        for gram in grams:
            postings.setdefault(gram, []).append(idx)
        return False
    counts = {"train": 0, "valid": 0}
    with (out/"train.txt").open("w", encoding="utf-8") as train, (out/"valid.txt").open("w", encoding="utf-8") as valid, (out/"sources.jsonl").open("w", encoding="utf-8") as sources:
        for lang in a.languages:
            ds = rows(lang)
            total = 0
            duplicates = 0
            for row in ds:
                text = " ".join(str(row.get("text", "")).split())
                if len(text) < 200:
                    continue
                digest = hashlib.sha256(text.encode("utf-8")).hexdigest()
                if digest in seen:
                    continue
                seen.add(digest)
                if duplicate(text):
                    duplicates += 1
                    continue
                split = "valid" if int(digest[:8], 16) % 10 == 0 else "train"
                if split == "valid" and total >= 5_000_000:
                    total += len(text)
                    continue
                (valid if split == "valid" else train).write(text + "\n")
                sources.write(json.dumps({"language":lang,"split":split,"sha256":digest,"title":row.get("title"),"url":row.get("url"),"id":row.get("id"),"source":"wikimedia/wikipedia:20231101."+lang,"license":"CC BY-SA (see source page)"}, ensure_ascii=False)+"\n")
                counts[split] += 1
                total += len(text)
                if total >= a.chars:
                    break
            print(lang, "characters", total, "near_duplicates_removed", duplicates, flush=True)
    print(json.dumps(counts), flush=True)
    print("Retain sources.jsonl for attribution. Check dataset license before distribution.")
if __name__ == "__main__":
    main()

# Training window: bounded corpus for the 72-hour CPU experiment.
