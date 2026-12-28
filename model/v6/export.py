"""Export QAT master weights as VLM6 (fixed 64-weight blocks)."""
import argparse
import hashlib
import struct
import sys
from pathlib import Path
import torch

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "v2"))
from tokenizer import ByteBPE


def i32(f, n):
    f.write(struct.pack("<i", int(n)))


def f32(f, n):
    f.write(struct.pack("<f", float(n)))


def string(f, s):
    b = s.encode("utf-8")
    i32(f, len(b))
    f.write(b)


def pack_sparse(t):
    t = t.detach().float().cpu().contiguous()
    if t.ndim != 2 or not torch.isfinite(t).all():
        raise ValueError("invalid sparse matrix")
    flat = t.flatten()
    groups = torch.nn.functional.pad(flat, (0, (-flat.numel()) % 64)).reshape(-1, 64)
    idx = groups.abs().argmax(dim=1)
    selected = groups.gather(1, idx[:, None]).squeeze(1)
    scale = selected.abs().mean().clamp_min(1e-12)
    signed = torch.where(selected < 0, -scale, scale)
    sparse = torch.zeros_like(groups).scatter_(1, idx[:, None], signed[:, None])
    sparse = sparse.flatten()[:flat.numel()].reshape_as(t)
    residual = (t - sparse).mean(dim=1)
    codes = (idx | ((selected >= 0).long() << 6)).to(torch.uint8)
    return scale.item(), residual.numpy().astype("<f4").tobytes(), codes.numpy().tobytes()


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--checkpoint", required=True)
    p.add_argument("--tokenizer", default="model/v2/tokenizer.json")
    p.add_argument("--out", default="app/src/main/assets/vladlm2.bin")
    a = p.parse_args()
    ck = torch.load(a.checkpoint, map_location="cpu", weights_only=True)
    tok = ByteBPE.load(a.tokenizer)
    cfg = ck["config"]
    if ck.get("tokenizer_sha256") != hashlib.sha256(Path(a.tokenizer).read_bytes()).hexdigest():
        raise ValueError("tokenizer fingerprint mismatch")
    if tok.vocab_size != cfg["vocab"] or not (256 <= cfg["vocab"] <= 8192 and 0 < cfg["width"] <= 512 and 0 < cfg["layers"] <= 12 and 0 < cfg["length"] <= 1024 and cfg["heads"] > 0 and cfg["width"] % cfg["heads"] == 0):
        raise ValueError("unsupported config")
    out = Path(a.out)
    out.parent.mkdir(parents=True, exist_ok=True)
    tmp = out.with_suffix(out.suffix + ".tmp")
    try:
        with tmp.open("wb") as f:
            f.write(b"VLM6")
            for key in ("vocab", "width", "heads", "layers", "length"):
                i32(f, cfg[key])
            i32(f, len(tok.merges))
            for x, y in tok.merges:
                i32(f, x); i32(f, y)
            tensors = sorted(ck["state"].items())
            i32(f, len(tensors))
            for name, t in tensors:
                t = t.detach().float().cpu().contiguous()
                if not torch.isfinite(t).all():
                    raise ValueError("nonfinite tensor: " + name)
                string(f, name); i32(f, t.ndim)
                for d in t.shape:
                    i32(f, d)
                if t.ndim == 2 and name.startswith("blocks."):
                    scale, residual, codes = pack_sparse(t)
                    f.write(bytes([4])); f32(f, scale); f.write(residual); f.write(codes)
                elif t.ndim == 2:
                    import numpy as np
                    arr = t.numpy()
                    scale = max(float(abs(arr).max()) / 127, 1e-12)
                    f.write(bytes([1])); f32(f, scale)
                    f.write(np.clip(np.rint(arr / scale), -127, 127).astype("i1").tobytes())
                else:
                    f.write(bytes([0])); f.write(t.numpy().astype("<f4").tobytes())
        tmp.replace(out)
    except Exception:
        tmp.unlink(missing_ok=True)
        raise
    print("Exported", out, out.stat().st_size, "bytes")


if __name__ == "__main__":
    main()
