# VLM6: full training pipeline

From the repository root, with Python, PyTorch and NumPy installed:

```bash
python model/v6/pipeline.py --corpus corpus.txt --work runs/vlm6
```

Supply a UTF-8 corpus, one document per line. Use only data you have permission to train on. The pipeline deduplicates exact lines and holds out approximately 5% by content hash, trains a small decoder from scratch with quantization-aware training, compares dense and sparse validation loss, and exports a packed model. It does not download data or provide pretrained weights. The corpus must be large enough for both splits to exceed the context length.

Outputs: `runs/vlm6/model.pt` (best weights), `model.last.pt` (resume state), `tokenizer.json`, `quality.json`, `vladlm2.bin`, and metrics. The packed file is not automatically included in the APK. Copy it to `app/src/main/assets/vladlm2.bin` only after checking quality and compatibility; then build and test on the phone.

Resume with the same corpus and architecture options and `--resume`. The step target is absolute. Training currently saves every 1000 steps and at the final step. Use a new work directory for a different corpus. GPU is used automatically if available; CPU training can be very slow.

This is an experimental small model, not a trained 20B model or a ChatGPT equivalent. A 20B model requires a separate scaling and compute plan; the current Android exporter limits width to 512 and layers to 12. Quantization reduces storage, not the need for training data or compute.

Run the packed math test:
```bash
python -m unittest discover -s model/v6 -p 'test_packed.py'
```
