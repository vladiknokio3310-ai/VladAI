"""Optional large-model training entry point. Requires a GPU training server.
Not compatible with the current Android runtime. Start from scratch.
"""
import sys
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "v2"))
import torch
from train import main

if __name__ == "__main__":
    if not torch.cuda.is_available():
        raise SystemExit("Large model requires a CUDA training server; CPU training disabled.")
    if torch.cuda.get_device_properties(0).total_memory < 40 * 1024**3:
        raise SystemExit("At least 40 GiB GPU memory required; more may be needed.")
    defaults = [
        "--width", "1024", "--heads", "16", "--layers", "25",
        "--length", "256", "--batch", "1", "--dropout", "0.15",
        "--steps", "10000", "--train", "model/v2/data/train.txt",
        "--valid", "model/v2/data/valid.txt",
        "--out", "model/v3/checkpoint.pt",
        "--tokenizer", "model/v3/tokenizer.json",
    ]
    sys.argv[1:1] = defaults
    main()
