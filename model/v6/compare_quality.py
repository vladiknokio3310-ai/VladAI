"""Compare dense and VLM6 approximated weights on identical held-out tokens."""
import argparse
import hashlib
import json
import math
from pathlib import Path
import sys
import torch

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "v2"))
import train
from train_qat import QATBlock


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--checkpoint", required=True)
    p.add_argument("--tokenizer", default="model/v2/tokenizer.json")
    p.add_argument("--valid", default="model/v2/data/valid.txt")
    p.add_argument("--rounds", type=int, default=8)
    p.add_argument("--batch", type=int, default=4)
    p.add_argument("--out", default="model/v6/quality.json")
    a = p.parse_args()
    if a.rounds < 1 or a.batch < 1:
        p.error("rounds and batch must be positive")
    ck = torch.load(a.checkpoint, map_location="cpu", weights_only=True)
    digest = hashlib.sha256(Path(a.tokenizer).read_bytes()).hexdigest()
    if ck.get("tokenizer_sha256") != digest:
        raise SystemExit("Tokenizer fingerprint mismatch")
    tok = train.ByteBPE.load(a.tokenizer)
    cfg = ck["config"]
    if tok.vocab_size != cfg["vocab"]:
        raise SystemExit("Vocabulary mismatch")
    data = train.encode_file(a.valid, tok)
    if len(data) < cfg["length"] + 2:
        raise SystemExit("Validation corpus too short")
    device = "cuda" if torch.cuda.is_available() else "cpu"
    dense = train.VladGPT(**cfg).to(device)
    dense.load_state_dict(ck["state"])
    dense.eval()
    original = train.CausalBlock
    try:
        train.CausalBlock = QATBlock
        sparse = train.VladGPT(**cfg).to(device)
    finally:
        train.CausalBlock = original
    sparse.load_state_dict(ck["state"])
    sparse.eval()
    # train.evaluate uses the same fixed random seed on each call.
    losses = {}
    for label, model in [("dense", dense), ("vlm6", sparse)]:
        loss = train.evaluate(model, data, cfg["length"], a.batch, device, a.rounds)
        if not math.isfinite(loss):
            raise SystemExit("Nonfinite validation loss: " + label)
        losses[label] = {"loss": loss, "perplexity": math.exp(min(loss, 20))}
    result = {"checkpoint_step": ck.get("step"), "device": device,
              "rounds": a.rounds, "batch": a.batch, "length": cfg["length"],
              "results": losses, "loss_delta_vlm6_minus_dense":
              losses["vlm6"]["loss"] - losses["dense"]["loss"],
              "note": "Same master weights; transformer approximation only. Not a packed Android benchmark."}
    out = Path(a.out)
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(result, indent=2), encoding="utf-8")
    print(json.dumps(result, indent=2))


if __name__ == "__main__":
    main()
