# VLM6 experiment
Run from the repository root with PyTorch installed:
```sh
python model/v6/test_qat.py
python model/v6/train_qat.py --help
```
Training uses the v2 loop and its normal dataset/tokenizer arguments. Only transformer linear matrices use a one-nonzero-per-64-elements approximation plus a per-row mean residual. The forward pass uses the approximation; gradients use a straight-through estimator. Checkpoints store full-precision master weights, not a compressed model. Training may be slower and use more memory.

The offline sparse_experiment.py reports an ideal bit estimate and weight error, not language quality or speed. Its estimate excludes headers and alignment. The compensation is a row-constant correction, not a guarantee of recovered quality.

VLM6 exporter and Android reader are experimental. Export a QAT checkpoint with:
```sh
python model/v6/export.py --checkpoint model/v2/checkpoint.pt
python -m unittest discover -s model/v6 -p 'test_packed.py'
```
The format stores one 7-bit index/sign code in a byte per 64 weights, plus one float32 scale per matrix and one float32 residual per row. Embeddings and output remain int8. Android computes the sparse product directly without expanding transformer weights. This is not 0.1 bits/weight overall. Compare validation loss, actual file size, RAM and generation speed against VLM5 before increasing model size. No measured speedup or quality gain is claimed. Tests must be run before using the model.
