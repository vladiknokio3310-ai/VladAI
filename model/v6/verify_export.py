"""Strict structural and checkpoint consistency verification for VLM6 exports."""
import argparse
import hashlib
import math
import struct
from pathlib import Path
import torch
import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'v2'))
from tokenizer import ByteBPE

def read_i(f):
    b=f.read(4)
    if len(b)!=4: raise ValueError("truncated int32")
    return struct.unpack("<i",b)[0]

def read_f(f):
    b=f.read(4)
    if len(b)!=4: raise ValueError("truncated float32")
    v=struct.unpack("<f",b)[0]
    if not math.isfinite(v): raise ValueError("non-finite float32")
    return v

def read_s(f):
    n=read_i(f)
    if n<0 or n>100000: raise ValueError("invalid string length")
    b=f.read(n)
    if len(b)!=n: raise ValueError("truncated string")
    return b.decode("utf-8")

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("--binary",required=True)
    p.add_argument("--checkpoint",required=True)
    p.add_argument("--tokenizer",default="model/v2/tokenizer.json")
    a=p.parse_args()
    ck=torch.load(a.checkpoint,map_location="cpu",weights_only=True)
    tok=ByteBPE.load(a.tokenizer)
    if ck.get("tokenizer_sha256")!=hashlib.sha256(Path(a.tokenizer).read_bytes()).hexdigest():
        raise ValueError("checkpoint tokenizer fingerprint mismatch")
    cfg,state=ck["config"],ck["state"]
    expected=[cfg[k] for k in ("vocab","width","heads","layers","length")]
    seen=set()
    with Path(a.binary).open("rb") as f:
        if f.read(4)!=b"VLM6": raise ValueError("bad VLM6 magic")
        got=[read_i(f) for _ in range(5)]
        if got!=expected: raise ValueError(f"config mismatch: {got} != {expected}")
        n=read_i(f)
        if n!=len(tok.merges): raise ValueError("BPE merge count mismatch")
        for pair in tok.merges:
            if (read_i(f),read_i(f))!=tuple(pair): raise ValueError("BPE merge mismatch")
        count=read_i(f)
        if count!=len(state): raise ValueError("tensor count mismatch")
        for _ in range(count):
            name=read_s(f); rank=read_i(f)
            if name not in state or name in seen: raise ValueError("unknown or duplicate tensor: "+name)
            seen.add(name)
            if rank not in (1, 2): raise ValueError("unsupported tensor rank")
            shape=tuple(read_i(f) for _ in range(rank))
            t=state[name].detach().cpu()
            if shape!=tuple(t.shape): raise ValueError("shape mismatch: "+name)
            size=t.numel(); kind=f.read(1)
            if len(kind)!=1: raise ValueError("missing tensor encoding")
            kind=kind[0]
            expected_kind=4 if rank==2 and name.startswith("blocks.") else 1 if rank==2 else 0
            if kind!=expected_kind: raise ValueError(f"unexpected encoding {kind} for {name}; expected {expected_kind}")
            if kind==4:
                if rank!=2 or not name.startswith("blocks."): raise ValueError("invalid sparse tensor: "+name)
                scale=read_f(f)
                if scale<0: raise ValueError("negative sparse scale")
                for _ in range(shape[0]): read_f(f)
                nbytes=(size+63)//64
                codes=f.read(nbytes)
                if len(codes)!=nbytes: raise ValueError("truncated sparse codes")
            elif kind==1:
                if rank!=2: raise ValueError("int8 encoding requires matrix")
                if read_f(f)<=0: raise ValueError("invalid int8 scale")
                if len(f.read(size))!=size: raise ValueError("truncated int8 tensor")
            elif kind==0:
                raw=f.read(size*4)
                if len(raw)!=size*4: raise ValueError("truncated fp32 tensor")
                vals=torch.frombuffer(bytearray(raw),dtype=torch.float32)
                if not torch.isfinite(vals).all(): raise ValueError("non-finite tensor: "+name)
            else: raise ValueError(f"unsupported tensor encoding {kind}: {name}")
        if seen!=set(state): raise ValueError("missing tensors: "+str(set(state)-seen))
        if f.read(1): raise ValueError("trailing bytes")
    print(f"PASS: VLM6 header, {len(tok.merges)} BPE merges, {len(seen)} tensors, encodings and EOF verified")
if __name__=="__main__": main()
