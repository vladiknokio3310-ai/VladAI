"""Export VladLM checkpoint to a portable little-endian binary for Android."""
import argparse, struct
import torch

def main():
    p=argparse.ArgumentParser()
    p.add_argument("checkpoint")
    p.add_argument("output")
    a=p.parse_args()
    ck=torch.load(a.checkpoint,map_location="cpu",weights_only=True)
    c=ck["config"]
    with open(a.output,"wb") as f:
        def integer(n): f.write(struct.pack("<i",n))
        def string(s):
            b=s.encode("utf-8")
            integer(len(b)); f.write(b)
        f.write(b"VLM1")
        for k in ("vocab","width","heads","layers","length"): integer(c[k])
        for ch in ck["chars"]: string(ch)
        state=ck["state"]
        keys=[k for k in state if not k.endswith(".mask")]
        integer(len(keys))
        for k in keys:
            t=state[k].detach().float().contiguous()
            string(k); integer(t.ndim)
            for d in t.shape: integer(d)
            f.write(t.numpy().astype("<f4").tobytes())
    print("Exported",a.output)
if __name__=="__main__": main()
