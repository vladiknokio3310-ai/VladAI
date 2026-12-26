"""Validate that exported Android tensors are complete and structurally consistent."""
import argparse,struct,torch
p=argparse.ArgumentParser();p.add_argument("checkpoint");p.add_argument("binary");a=p.parse_args()
ck=torch.load(a.checkpoint,map_location="cpu",weights_only=True)
expected={k:v for k,v in ck["state"].items() if not k.endswith(".mask")}
with open(a.binary,"rb") as f:
    assert f.read(4)==b"VLM1","bad magic"
    dims=struct.unpack("<5i",f.read(20))
    c=ck["config"]
    assert dims==(c["vocab"],c["width"],c["heads"],c["layers"],c["length"]),(dims,c)
    def read_string():
        n=struct.unpack("<i",f.read(4))[0]
        assert 0<=n<=65536
        return f.read(n).decode("utf-8")
    chars=[read_string() for _ in range(dims[0])]
    assert chars==ck["chars"],"tokenizer mismatch"
    count=struct.unpack("<i",f.read(4))[0]
    found={}
    for _ in range(count):
        name=read_string();rank=struct.unpack("<i",f.read(4))[0]
        shape=tuple(struct.unpack("<i",f.read(4))[0] for _ in range(rank))
        raw=f.read(4*int(torch.tensor(shape).prod().item()))
        assert len(raw)==4*int(torch.tensor(shape).prod().item()),"truncated tensor "+name
        found[name]=(shape,len(raw))
    assert set(found)==set(expected),(set(expected)-set(found),set(found)-set(expected))
    for name,t in expected.items():assert found[name][0]==tuple(t.shape),name
    assert f.read(1)==b"","unexpected trailing bytes"
print("PASS: tokenizer, config and",len(found),"tensors verified")
