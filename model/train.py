"""Train an original small decoder-only language model from scratch.
No pretrained weights or external AI API. Requires Python 3 and PyTorch.
Usage: python train.py --text corpus.txt --out checkpoint.pt
       python train.py --sample checkpoint.pt --prompt "Привет"
"""
import argparse
import math
import torch
from torch import nn
from torch.nn import functional as F

class Block(nn.Module):
    def __init__(self, width, heads, length):
        super().__init__()
        self.heads = heads
        self.norm1 = nn.LayerNorm(width)
        self.norm2 = nn.LayerNorm(width)
        self.qkv = nn.Linear(width, 3 * width)
        self.proj = nn.Linear(width, width)
        self.mlp = nn.Sequential(nn.Linear(width, 4*width), nn.GELU(approximate="tanh"), nn.Linear(4*width, width))
        self.register_buffer("mask", torch.tril(torch.ones(length, length)))
    def forward(self, x):
        batch, time, width = x.shape
        q,k,v = self.qkv(self.norm1(x)).split(width, dim=-1)
        def heads(t):
            return t.view(batch,time,self.heads,width//self.heads).transpose(1,2)
        q,k,v = heads(q),heads(k),heads(v)
        scores = q @ k.transpose(-2,-1) / math.sqrt(width//self.heads)
        scores = scores.masked_fill(self.mask[:time,:time] == 0, float("-inf"))
        z = (scores.softmax(dim=-1) @ v).transpose(1,2).contiguous().view(batch,time,width)
        x = x + self.proj(z)
        return x + self.mlp(self.norm2(x))

class VladLM(nn.Module):
    def __init__(self, vocab, width=128, heads=4, layers=4, length=128):
        super().__init__()
        if width % heads:
            raise ValueError("width must be divisible by heads")
        self.length = length
        self.tokens = nn.Embedding(vocab,width)
        self.positions = nn.Embedding(length,width)
        self.blocks = nn.Sequential(*(Block(width,heads,length) for _ in range(layers)))
        self.norm = nn.LayerNorm(width)
        self.output = nn.Linear(width,vocab,bias=False)
    def forward(self, ids):
        t = ids.shape[1]
        x = self.tokens(ids) + self.positions(torch.arange(t,device=ids.device))
        return self.output(self.norm(self.blocks(x)))
    @torch.no_grad()
    def generate(self, ids, count, temperature):
        for _ in range(count):
            logits = self(ids[:,-self.length:])[:,-1,:] / temperature
            next_id = torch.multinomial(logits.softmax(-1),1)
            ids = torch.cat((ids,next_id),dim=1)
        return ids

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--text")
    p.add_argument("--out",default="checkpoint.pt")
    p.add_argument("--sample")
    p.add_argument("--prompt",default="Привет")
    p.add_argument("--steps",type=int,default=2000)
    p.add_argument("--batch",type=int,default=16)
    p.add_argument("--length",type=int,default=128)
    p.add_argument("--width",type=int,default=128)
    p.add_argument("--heads",type=int,default=4)
    p.add_argument("--layers",type=int,default=4)
    p.add_argument("--temperature",type=float,default=0.8)
    p.add_argument("--count",type=int,default=200)
    a=p.parse_args()
    device="cuda" if torch.cuda.is_available() else "cpu"
    torch.manual_seed(42)
    if a.sample:
        if a.temperature <= 0: p.error("temperature must be positive")
        ck=torch.load(a.sample,map_location=device,weights_only=True)
        chars=ck["chars"]
        model=VladLM(**ck["config"]).to(device)
        model.load_state_dict(ck["state"])
        model.eval()
        lookup={c:i for i,c in enumerate(chars)}
        ids=[lookup.get(c,0) for c in a.prompt] or [0]
        x=torch.tensor([ids],dtype=torch.long,device=device)
        result=model.generate(x,a.count,a.temperature)[0].tolist()
        print("".join(chars[i] for i in result))
        return
    if not a.text: p.error("--text is required for training")
    if min(a.length,a.batch,a.steps,a.width,a.heads,a.layers)<1: p.error("positive parameters required")
    with open(a.text,encoding="utf-8") as f: corpus=f.read()
    chars=sorted(set(corpus))
    if len(corpus)<a.length+2 or len(chars)<2: p.error("corpus too small")
    lookup={c:i for i,c in enumerate(chars)}
    data=torch.tensor([lookup[c] for c in corpus],dtype=torch.long)
    config=dict(vocab=len(chars),width=a.width,heads=a.heads,layers=a.layers,length=a.length)
    model=VladLM(**config).to(device)
    optimizer=torch.optim.AdamW(model.parameters(),lr=3e-4)
    print("Device:",device,"parameters:",sum(x.numel() for x in model.parameters()))
    model.train()
    for step in range(a.steps):
        starts=torch.randint(len(data)-a.length,(a.batch,))
        x=torch.stack([data[i:i+a.length] for i in starts]).to(device)
        y=torch.stack([data[i+1:i+a.length+1] for i in starts]).to(device)
        logits=model(x)
        loss=F.cross_entropy(logits.reshape(-1,len(chars)),y.reshape(-1))
        optimizer.zero_grad(set_to_none=True)
        loss.backward()
        torch.nn.utils.clip_grad_norm_(model.parameters(),1.0)
        optimizer.step()
        if step%100==0: print(step,float(loss.detach()))
    torch.save(dict(chars=chars,config=config,state=model.state_dict()),a.out)
    print("Saved",a.out)
if __name__=="__main__":
    main()
