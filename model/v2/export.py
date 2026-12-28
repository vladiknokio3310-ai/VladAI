"""Export VladAI v2 checkpoint and BPE merges to little-endian VLM2."""
import argparse,struct
from pathlib import Path
import torch
from tokenizer import ByteBPE

def i32(f,n):f.write(struct.pack("<i",int(n)))
def string(f,s):
    b=s.encode("utf-8");i32(f,len(b));f.write(b)
def main():
    p=argparse.ArgumentParser()
    p.add_argument("--checkpoint",default="model/v2/checkpoint.pt")
    p.add_argument("--tokenizer",default="model/v2/tokenizer.json")
    p.add_argument("--int8",action="store_true",help="Quantize 2D weights to symmetric int8 per tensor")
    p.add_argument("--int4",action="store_true")
    p.add_argument("--mixed1",action="store_true",help="Binary transformer matrices; int8 embeddings and output")
    p.add_argument("--out",default="app/src/main/assets/vladlm2.bin")
    a=p.parse_args()
    ck=torch.load(a.checkpoint,map_location="cpu",weights_only=True)
    tok=ByteBPE.load(a.tokenizer);cfg=ck["config"]
    if tok.vocab_size!=cfg["vocab"]:raise ValueError("tokenizer/model vocabulary mismatch")
    import hashlib
    fingerprint=hashlib.sha256(Path(a.tokenizer).read_bytes()).hexdigest()
    if ck.get("tokenizer_sha256")!=fingerprint:
        raise ValueError("Missing or mismatched tokenizer fingerprint; refusing export")
    if cfg["width"]>512 or cfg["layers"]>12 or cfg["length"]>1024 or cfg["vocab"]>8192:
        raise ValueError("Model exceeds Android VLM2 runtime limits")
    state=ck["state"]
    out=Path(a.out);out.parent.mkdir(parents=True,exist_ok=True)
    with out.open("wb") as f:
        f.write(b"VLM5" if a.mixed1 else b"VLM4" if a.int4 else b"VLM3" if a.int8 else b"VLM2")
        for key in ("vocab","width","heads","layers","length"):i32(f,cfg[key])
        i32(f,len(tok.merges))
        for x,y in tok.merges:i32(f,x);i32(f,y)
        tensors=[(k,v.detach().cpu().contiguous().float()) for k,v in sorted(state.items())]
        i32(f,len(tensors))
        for name,t in tensors:
            string(f,name);i32(f,t.ndim)
            for d in t.shape:i32(f,d)
            if a.mixed1:
                import numpy as np
                arr=t.numpy()
                if t.ndim==2 and name.startswith("blocks."):
                    scale=max(float(np.mean(np.abs(arr))),1e-12)
                    bits=np.packbits((arr.reshape(-1)>=0).astype(np.uint8),bitorder="little")
                    f.write(bytes([3]));f.write(struct.pack("<f",scale));f.write(bits.tobytes())
                elif t.ndim==2:
                    scale=max(float(np.max(np.abs(arr)))/127.0,1e-12)
                    f.write(bytes([1]));f.write(struct.pack("<f",scale))
                    f.write(np.clip(np.rint(arr/scale),-127,127).astype("i1").tobytes())
                else:
                    f.write(bytes([0]));f.write(arr.astype("<f4",copy=False).tobytes(order="C"))
            elif a.int4:
                import numpy as np
                arr=t.numpy()
                if t.ndim==2:
                    scale=max(float(np.max(np.abs(arr)))/7.0,1e-12)
                    q=(np.clip(np.rint(arr/scale),-7,7).astype(np.int8).reshape(-1)+8).astype(np.uint8)
                    if len(q)%2:q=np.append(q,np.uint8(8))
                    packed=q[0::2]|(q[1::2]<<4)
                    f.write(bytes([2]));f.write(struct.pack("<f",scale));f.write(packed.tobytes())
                else:
                    f.write(bytes([0]));f.write(arr.astype("<f4",copy=False).tobytes(order="C"))
            elif a.int8:
                import numpy as np
                arr=t.numpy()
                if t.ndim==2:
                    scale=max(float(np.max(np.abs(arr)))/127.0,1e-12)
                    f.write(bytes([1]));f.write(struct.pack("<f",scale))
                    f.write(np.clip(np.rint(arr/scale),-127,127).astype("i1").tobytes())
                else:
                    f.write(bytes([0]));f.write(arr.astype("<f4",copy=False).tobytes(order="C"))
            else:
                f.write(t.numpy().astype("<f4",copy=False).tobytes(order="C"))
    print(f"Exported {out} ({out.stat().st_size} bytes), vocab={tok.vocab_size}, tensors={len(tensors)}")
if __name__=="__main__":main()
