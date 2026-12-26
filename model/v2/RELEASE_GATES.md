# VladAI v2 quality gates

A v2 APK is releasable only when all gates pass:

1. BPE round-trip tests pass for Cyrillic, Latin, punctuation, emoji and hierarchical merges.
2. Training and validation corpora are distinct and both contain enough tokens for the configured context.
3. Training completes and emits finite train/validation loss and perplexity.
4. Checkpoint, tokenizer and VLM2 export agree exactly.
5. The Android runtime implements the same RMSNorm and recursive BPE merge semantics as Python.
6. Gradle builds the app with the exported model asset.
7. The APK asset bytes equal the exported VLM2 bytes.
8. Device tests are still required for actual generation quality, latency, memory and thermal behavior.

## Current release boundary

The current model is a tiny bootstrap model trained on a small curated corpus and a short CI run.
Passing engineering gates proves packaging and format consistency, not ChatGPT-level capability.
On-device speed and answer quality remain unverified until the APK is installed and tested on target phones.
