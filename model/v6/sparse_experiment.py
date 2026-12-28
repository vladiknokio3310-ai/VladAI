"""Experimental sparse VLM6 weight approximation. Offline only; not Android compatible.

One signed weight per block of K consecutive elements. Optional per-row
residual mean adds a rank-one correction. No training or speed claims.
"""
import argparse
import json
import torch


def approximate(weight, block=64, compensate=True):
    if weight.ndim != 2 or block < 2:
        raise ValueError("expected matrix and block >= 2")
    w = weight.detach().float().cpu().contiguous()
    if not torch.isfinite(w).all():
        raise ValueError("nonfinite weights")
    rows, cols = w.shape
    flat = w.flatten()
    pad = (-flat.numel()) % block
    padded = torch.nn.functional.pad(flat, (0, pad)).reshape(-1, block)
    idx = padded.abs().argmax(dim=1)
    selected = padded.gather(1, idx[:, None]).squeeze(1)
    scale = selected.abs().mean().clamp_min(1e-12)
    signs = torch.where(selected < 0, -1., 1.)
    sparse = torch.zeros_like(padded)
    sparse.scatter_(1, idx[:, None], (signs * scale)[:, None])
    sparse = sparse.flatten()[:flat.numel()].reshape_as(w)
    correction = (w - sparse).mean(dim=1, keepdim=True) if compensate else torch.zeros(rows, 1)
    restored = sparse + correction
    bits_per_index = (block - 1).bit_length()
    # Ideal packed estimate; excludes headers and tensor alignment.
    bits = idx.numel() * (bits_per_index + 1) + 32
    if compensate:
        bits += rows * 32
    error = (w - restored).square().mean().sqrt()
    baseline = w.square().mean().sqrt()
    stats = {"shape": [rows, cols], "block": block,
             "compensation": compensate, "estimated_bits_per_weight": bits / w.numel(),
             "rmse": error.item(), "relative_rmse": (error / baseline.clamp_min(1e-12)).item()}
    return restored, stats


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--checkpoint", required=True)
    p.add_argument("--block", type=int, default=64)
    p.add_argument("--no-compensation", action="store_true")
    args = p.parse_args()
    ck = torch.load(args.checkpoint, map_location="cpu", weights_only=True)
    for name, tensor in ck["state"].items():
        if tensor.ndim == 2 and name.startswith("blocks."):
            _, stats = approximate(tensor, args.block, not args.no_compensation)
            print(json.dumps({"name": name, **stats}))


if __name__ == "__main__":
    main()
