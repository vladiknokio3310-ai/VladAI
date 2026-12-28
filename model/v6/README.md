# VLM6 experiment
Run from the repository root with PyTorch installed:
```sh
python model/v6/test_qat.py
python model/v6/train_qat.py --help
```
Training uses the v2 loop and its normal dataset/tokenizer arguments. Only transformer linear matrices use a one-nonzero-per-64-elements approximation plus a per-row mean residual. The forward pass uses the approximation; gradients use a straight-through estimator. Checkpoints store full-precision master weights, not a compressed model. Training may be slower and use more memory.

The offline sparse_experiment.py reports an ideal bit estimate and weight error, not language quality or speed. Its estimate excludes headers and alignment. The compensation is a row-constant correction, not a guarantee of recovered quality.

No VLM6 packed exporter or Android runtime is included yet. Existing VLM2–5 export does not preserve this approximation. Compare validation loss and generation speed against the original model before increasing model size. No measured speedup or quality gain is claimed.
