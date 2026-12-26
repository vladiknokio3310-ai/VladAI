"""Train VladLM from scratch. No pretrained weights or external AI API.
Example: python model/train.py --text model/corpus.txt --out model/checkpoint.pt
"""
import argparse, json, math, os, random, tempfile
import torch
from torch import nn
from torch.nn import functional as F

class Block(nn.Module):
    def __init__(self, width, heads, length):
        super().__init__()
        self.heads=heads
        self.norm1=nn.LayerNorm(width); self.norm2=nn.LayerNorm(width)
        self.qkv=nn.Linear(width,3*width); self.proj=nn.Linear(width,width)
        self.mlp=nn.Sequential(nn.Linear(width,4*width),nn.GELU(approximate="tanh"),nn.Linear(4*width,width))
        self.register_buffer("mask",torch.tril(torch.ones(length,length)))
    def forward(self,x):
        b,t,w=x.shape
        q,k,v=self.qkv(self.norm1(x)).split(w,dim=-1)
        def split(z): return z.view(b,t,self.heads,w//self.heads).transpose(1,2)
        q,k,v=split(q),split(k),split(v)
        score=(q@k.transpose(-2,-1))/math.sqrt(w//self.heads)
        score=score.masked_fill(self.mask[:t,:t]==0,float("-inf"))
        z=(score.softmax(-1)@v).transpose(1,2).contiguous().view(b,t,w)
        x=x+self.proj(z)
        return x+self.mlp(self.norm2(x))

class VladLM(nn.Module):
    def __init__(self,vocab,width=128,heads=4,layers=4,length=128):
        super().__init__()
        if width%heads: raise ValueError("width must be divisible by heads")
        self.length=length
        self.tokens=nn.Embedding(vocab,width); self.positions=nn.Embedding(length,width)
        self.blocks=nn.Sequential(*(Block(width,heads,length) for _ in range(layers)))
        self.norm=nn.LayerNorm(width); self.output=nn.Linear(width,vocab,bias=False)
    def forward(self,ids):
        t=ids.shape[1]
        x=self.tokens(ids)+self.positions(torch.arange(t,device=ids.device))
        return self.output(self.norm(self.blocks(x)))
    @torch.no_grad()
    def generate(self,ids,count,temperature=0.8,top_k=40):
        for _ in range(count):
            logits=self(ids[:,-self.length:])[:,-1,:]/max(temperature,0.05)
            if top_k and top_k<logits.size(-1):
                cutoff=torch.topk(logits,top_k).values[:,-1,None]
                logits=logits.masked_fill(logits<cutoff,float("-inf"))
            ids=torch.cat((ids,torch.multinomial(logits.softmax(-1),1)),dim=1)
        return ids

def evaluate(model,data,length,batch,device):
    model.eval()
    with torch.no_grad():
        losses=[]
        for _ in range(20):
            starts=torch.randint(max(1,len(data)-length-1),(batch,))
            x=torch.stack([data[i:i+length] for i in starts]).to(device)
            y=torch.stack([data[i+1:i+length+1] for i in starts]).to(device)
            losses.append(F.cross_entropy(model(x).reshape(-1,model.output.out_features),y.reshape(-1)).item())
    model.train()
    return sum(losses)/len(losses)

def save_checkpoint(path,model,optimizer,chars,config,step,loss):
    payload=dict(chars=chars,config=config,state=model.state_dict(),optimizer=optimizer.state_dict(),step=step,loss=loss)
    folder=os.path.dirname(os.path.abspath(path))
    fd,tmp=tempfile.mkstemp(prefix=".vladlm-",suffix=".pt",dir=folder); os.close(fd)
    try:
        torch.save(payload,tmp); os.replace(tmp,path)
    finally:
        if os.path.exists(tmp): os.remove(tmp)

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--text"); p.add_argument("--out",default="checkpoint.pt")
    p.add_argument("--sample"); p.add_argument("--prompt",default="Привет")
    p.add_argument("--steps",type=int,default=3000); p.add_argument("--batch",type=int,default=16)
    p.add_argument("--length",type=int,default=128); p.add_argument("--width",type=int,default=128)
    p.add_argument("--heads",type=int,default=4); p.add_argument("--layers",type=int,default=4)
    p.add_argument("--temperature",type=float,default=0.8); p.add_argument("--top-k",type=int,default=40)
    p.add_argument("--count",type=int,default=200); p.add_argument("--resume",action="store_true")
    p.add_argument("--metrics-out",default="model/metrics.jsonl")
    a=p.parse_args()
    device="cuda" if torch.cuda.is_available() else "cpu"
    torch.manual_seed(42); random.seed(42)
    if a.sample:
        ck=torch.load(a.sample,map_location=device,weights_only=True)
        model=VladLM(**ck["config"]).to(device); model.load_state_dict(ck["state"]); model.eval()
        lookup={c:i for i,c in enumerate(ck["chars"])}
        ids=[lookup.get(c,0) for c in a.prompt] or [0]
        result=model.generate(torch.tensor([ids],device=device),a.count,a.temperature,a.top_k)[0].tolist()
        print("".join(ck["chars"][i] for i in result)); return
    if not a.text: p.error("--text is required")
    if min(a.length,a.batch,a.steps,a.width,a.heads,a.layers)<1: p.error("all training parameters must be positive")
    with open(a.text,encoding="utf-8") as f: corpus=f.read()
    chars=sorted(set(corpus))
    if len(corpus)<a.length*4 or len(chars)<8: p.error("corpus too small; collect more licensed text")
    lookup={c:i for i,c in enumerate(chars)}
    data=torch.tensor([lookup[c] for c in corpus],dtype=torch.long)
    split=max(a.length+2,int(len(data)*0.95))
    train_data=data[:split]; val_data=data[split:] if len(data)-split>a.length+2 else data[-max(a.length*2,4):]
    config=dict(vocab=len(chars),width=a.width,heads=a.heads,layers=a.layers,length=a.length)
    model=VladLM(**config).to(device)
    optimizer=torch.optim.AdamW(model.parameters(),lr=3e-4,weight_decay=0.01)
    start=0
    if a.resume:
        ck=torch.load(a.out,map_location=device,weights_only=True)
        if ck["config"]!=config or ck["chars"]!=chars: p.error("resume checkpoint config/corpus vocabulary mismatch")
        model.load_state_dict(ck["state"])
        if "optimizer" in ck: optimizer.load_state_dict(ck["optimizer"])
        start=int(ck.get("step",0))
    print("Device:",device,"parameters:",sum(x.numel() for x in model.parameters()),"chars:",len(chars),"corpus:",len(data),"resume:",start,flush=True)
    model.train()
    best_val=float("inf")
    if a.resume and os.path.exists(a.out+".best.pt"):
        best_ck=torch.load(a.out+".best.pt",map_location="cpu",weights_only=True)
        best_val=float(best_ck.get("best_val",best_ck.get("loss",float("inf"))))
    metrics_path=a.metrics_out
    if metrics_path:
        os.makedirs(os.path.dirname(os.path.abspath(metrics_path)),exist_ok=True)
        if not a.resume and os.path.exists(metrics_path): os.remove(metrics_path)
    for step in range(start,start+a.steps):
        starts=torch.randint(max(1,len(train_data)-a.length-1),(a.batch,))
        x=torch.stack([train_data[i:i+a.length] for i in starts]).to(device)
        y=torch.stack([train_data[i+1:i+a.length+1] for i in starts]).to(device)
        logits=model(x); loss=F.cross_entropy(logits.reshape(-1,len(chars)),y.reshape(-1))
        optimizer.zero_grad(set_to_none=True); loss.backward()
        torch.nn.utils.clip_grad_norm_(model.parameters(),1.0); optimizer.step()
        if step%250==0 or step==start+a.steps-1:
            val=evaluate(model,val_data,a.length,a.batch,device)
            improved=val<best_val
            if improved: best_val=val
            record={"step":step+1,"train_loss":float(loss.item()),"val_loss":float(val),"perplexity":float(math.exp(min(val,20))),"best_val_loss":float(best_val),"best_checkpoint":bool(improved)}
            print(json.dumps(record,ensure_ascii=False),flush=True)
            save_checkpoint(a.out,model,optimizer,chars,config,step+1,val)
            if improved:
                save_checkpoint(a.out+".best.pt",model,optimizer,chars,config,step+1,val)
                best_ck=torch.load(a.out+".best.pt",map_location="cpu",weights_only=False)
                best_ck["best_val"]=best_val
                torch.save(best_ck,a.out+".best.pt")
            if metrics_path:
                with open(metrics_path,"a",encoding="utf-8") as mf: mf.write(json.dumps(record,ensure_ascii=False)+"\\n")
    print("Saved latest:",a.out,"best:",a.out+".best.pt","best_val_loss:",best_val,flush=True)
if __name__=="__main__": main()
