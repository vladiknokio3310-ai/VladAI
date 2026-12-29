"""VLM6 quantization-aware training experiment (not an Android export).

Run from repo root: python model/v6/train_qat.py --help
Uses v2 training loop; only transformer linear weights are approximated.
Checkpoints contain full-precision master weights. Do not export them with
the v2 exporter expecting VLM6: a matching packed exporter/runtime is needed.
"""
import sys
from pathlib import Path
import torch
from torch import nn
from torch.nn import functional as F

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "v2"))
import train


def quantize(w, block=64):
    """One signed nonzero per flattened block plus per-row residual mean."""
    if w.ndim != 2 or block < 2:
        raise ValueError("expected matrix and block >= 2")
    flat = w.reshape(-1)
    pad = (-flat.numel()) % block
    groups = F.pad(flat, (0, pad)).reshape(-1, block)
    idx = groups.detach().abs().argmax(dim=1, keepdim=True)
    chosen = groups.detach().gather(1, idx)
    scale = chosen.abs().mean()
    signed = torch.where(chosen < 0, -scale, scale)
    sparse = torch.zeros_like(groups).scatter(1, idx, signed)
    sparse = sparse.reshape(-1)[:flat.numel()].reshape_as(w)
    correction = (w.detach() - sparse).mean(dim=1, keepdim=True)
    return sparse + correction


class SparseLinear(nn.Linear):
    def forward(self, x):
        q = quantize(self.weight)
        # Straight-through estimator: train master weights using identity gradient.
        effective = self.weight + (q - self.weight).detach()
        return F.linear(x, effective, self.bias)


OriginalBlock = train.CausalBlock


class QATBlock(OriginalBlock):
    def __init__(self, width, heads, dropout):
        super().__init__(width, heads, dropout)
        for name in ("qkv", "proj", "fc1", "fc2"):
            old = getattr(self, name)
            new = SparseLinear(old.in_features, old.out_features, bias=old.bias is not None)
            new.load_state_dict(old.state_dict())
            setattr(self, name, new)


if __name__ == "__main__":
    train.CausalBlock = QATBlock
    train.main()
