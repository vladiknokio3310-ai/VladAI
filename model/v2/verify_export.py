"""Strict VLM2 binary and tokenizer/checkpoint consistency check."""
import argparse,struct
from pathlib import Path
import torch
from tokenizer import ByteBPE

def read_i(f):return struct.unpack("<i",f.read(4))[0]
def read_s(f):
    n=read_i(f)
    if n<0 or n>100000:raise ValueError("invalid string size")
    b=f.read(n)
    if len(b)!=n:raise ValueError("truncated string")
    return b.decode("utf-8")
def main():
    p=argparse.ArgumentParser()
    p.add_argument("--binary",default="app/src/main/assets/vladlm2.bin")
    p.add_argument("--checkpoint",default="model/v2/checkpoint.pt")
    p.add_argument("--tokenizer",default="model/v2/tokenizer.json")
    a=p.parse_args()
    ck=torch.load(a.checkpoint,map_location="cpu",weights_only=True)
    tok=ByteBPE.load(a.tokenizer);cfg=ck["config"];state=ck["state"]
    with Path(a.binary).open("rb") as f:
        if f.read(4)!=b"VLM2":raise ValueError("bad magic")
        got=[read_i(f) for _ in range(5)]
        want=[cfg[k] for k in ("vocab","width","heads","layers","length")]
        if got!=want:raise ValueError(f"config mismatch {got} != {want}")
        n=read_i(f)
        if n!=len(tok.merges):raise ValueError("merge count mismatch")
        for pair in tok.merges:
            if (read_i(f),read_i(f))!=tuple(pair):raise ValueError("merge mismatch")
        count=read_i(f)
        if count!=len(state):raise ValueError("tensor count mismatch")
        for _ in range(count):
            name=read_s(f);rank=read_i(f)
            shape=tuple(read_i(f) for _ in range(rank))
            if name not in state or shape!=tuple(state[name].shape):raise ValueError(f"tensor shape mismatch: {name}")
            size=1
            for d in shape:size*=d
            raw=f.read(size*4)
            if len(raw)!=size*4:raise ValueError(f"truncated tensor: {name}")
            vals=torch.frombuffer(bytearray(raw),dtype=torch.float32)
            expected=state[name].detach().cpu().float().reshape(-1)
            if not torch.allclose(vals,expected,rtol=1e-5,atol=1e-6):raise ValueError(f"tensor values mismatch: {name}")
        if f.read(1):raise ValueError("unexpected trailing bytes")
    print("PASS: VLM2 header, BPE merges, every tensor and exact EOF verified")
if __name__=="__main__":main()
