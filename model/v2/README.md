# VladAI v2 — native language-model pipeline

This directory contains an experimental decoder-only Transformer trained from scratch.
It is not a ChatGPT-scale model. Its purpose is to make the training/export/runtime
pipeline reproducible and measurable before increasing model size and data.

## Pipeline

1. Prepare UTF-8 instruction examples in `data/train.txt` and held-out examples in
   `data/valid.txt`. Do not copy validation examples into the training file.
2. Train a byte-level BPE tokenizer on the training text only.
3. Train `VladGPT` with causal attention, RMSNorm, tied token embeddings and AdamW.
4. Save the best validation checkpoint and a resumable last checkpoint.
5. Export the checkpoint and BPE merges to `VLM2`.
6. Strictly verify every tensor and tokenizer merge before building Android.
7. Package `vladlm2.bin` into the APK and verify the exact bytes in the APK.

## Local commands

```bash
pip install torch
python model/v2/test_tokenizer.py
python model/v2/train.py --train model/v2/data/train.txt --valid model/v2/data/valid.txt --steps 1000 --width 128 --heads 4 --layers 4 --length 128 --batch 8
python model/v2/export.py --checkpoint model/v2/checkpoint.pt --tokenizer model/v2/tokenizer.json
python model/v2/verify_export.py
```

For a resumed run, increase `--steps` and pass `--resume`. The current checkpoint
format stores optimizer state in `checkpoint.last.pt`.

## Android

`VladLM2.java` is an experimental CPU runtime. The runtime must use the same
RMSNorm and BPE merge semantics as Python. The CI package check validates the
binary format and APK inclusion; device testing is still required for latency,
memory use and response quality.

## Limitations

The included corpus is a small bootstrap dataset, not a broad knowledge source.
A short CI run validates engineering correctness, not useful general intelligence.
Never describe this model as equivalent to ChatGPT. Scale only after evaluating
held-out loss, instruction-following tests, repetition, and factual reliability.
