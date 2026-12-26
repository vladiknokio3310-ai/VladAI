"""Regression tests for the byte-level BPE tokenizer."""
from tokenizer import ByteBPE

def main():
    source = ("привет привет\nhello hello\nнейросеть transformer\n" * 40)
    tok = ByteBPE().train(source, vocab_size=400, min_frequency=2)
    assert tok.vocab_size > 256, "BPE did not learn any merges"
    samples = ["Привет, мир! 🌍", "русский English 123", "строка с пробелами\nи переносом", "ё Ё — тест"]
    for sample in samples:
        ids = tok.encode(sample)
        assert tok.decode(ids) == sample, (sample, tok.decode(ids))
        assert all(0 <= i < tok.vocab_size for i in ids)
    # Ensure learned merges can compose into merges of earlier merged tokens.
    assert any(a >= 256 or b >= 256 for a, b in tok.merges), "test corpus did not produce hierarchical merges"
    print("PASS: UTF-8 round trips, vocabulary bounds and hierarchical BPE merges")

if __name__ == "__main__":
    main()
