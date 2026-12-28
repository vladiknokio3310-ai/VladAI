"""Regression tests for the byte-level BPE tokenizer."""
import random
from tokenizer import ByteBPE


def reference_encode(text, merges):
    """Original straightforward merge loop, retained as a correctness oracle."""
    ranks = {tuple(pair): rank for rank, pair in enumerate(merges)}
    ids = list(text.encode("utf-8"))
    while len(ids) > 1:
        best = None
        best_rank = None
        for i in range(len(ids) - 1):
            rank = ranks.get((ids[i], ids[i + 1]))
            if rank is not None and (best_rank is None or rank < best_rank):
                best, best_rank = i, rank
        if best is None:
            break
        ids[best:best + 2] = [256 + best_rank]
    return ids


def main():
    source = ("привет привет\nhello hello\nнейросеть transformer\n" * 40)
    tok = ByteBPE().train(source, vocab_size=400, min_frequency=2)
    assert tok.vocab_size > 256, "BPE did not learn any merges"
    samples = ["Привет, мир! 🌍", "русский English 123",
               "строка с пробелами\nи переносом", "ё Ё — тест",
               ("long wikipedia-like text with repeated phrases " * 300)]
    for sample in samples:
        ids = tok.encode(sample)
        assert tok.decode(ids) == sample, (sample[:80], tok.decode(ids[:20]))
        assert ids == reference_encode(sample, tok.merges), "heap encoder differs from reference"
        assert all(0 <= i < tok.vocab_size for i in ids)

    # Check deterministic parity across varied byte sequences and merge patterns.
    rng = random.Random(20261229)
    for _ in range(100):
        sample = bytes(rng.randrange(256) for _ in range(rng.randrange(0, 256))).decode(
            "utf-8", errors="replace")
        assert tok.encode(sample) == reference_encode(sample, tok.merges)

    assert any(a >= 256 or b >= 256 for a, b in tok.merges), (
        "test corpus did not produce hierarchical BPE merges")
    print("PASS: UTF-8 round trips, vocabulary bounds, hierarchical merges and heap/reference parity")


if __name__ == "__main__":
    main()
