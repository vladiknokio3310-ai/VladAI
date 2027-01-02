"""Train a small decoder-only instruction model from scratch using byte-level BPE."""
import argparse,json,math,random,time
from pathlib import Path
import torch
from torch import nn
from torch.nn import functional as F
from tokenizer import ByteBPE

class RMSNorm(nn.Module):
    def __init__(self,dim):
        super().__init__(); self.scale=nn.Parameter(torch.ones(dim))
    def forward(self,x):
        return x*torch.rsqrt(x.pow(2).mean(-1,keepdim=True)+1e-6)*self.scale

class CausalBlock(nn.Module):
    def __init__(self,width,heads,dropout):
        super().__init__()
        self.heads=heads; self.norm1=RMSNorm(width); self.norm2=RMSNorm(width)
        self.qkv=nn.Linear(width,3*width,bias=False); self.proj=nn.Linear(width,width,bias=False)
        self.fc1=nn.Linear(width,4*width); self.fc2=nn.Linear(4*width,width)
        self.drop=nn.Dropout(dropout)
    def forward(self,x):
        b,t,w=x.shape; d=w//self.heads
        q,k,v=self.qkv(self.norm1(x)).chunk(3,dim=-1)
        def shape(z):return z.view(b,t,self.heads,d).transpose(1,2)
        q,k,v=shape(q),shape(k),shape(v)
        a=F.scaled_dot_product_attention(q,k,v,is_causal=True)
        a=a.transpose(1,2).contiguous().view(b,t,w)
        x=x+self.drop(self.proj(a))
        x=x+self.drop(self.fc2(F.gelu(self.fc1(self.norm2(x)), approximate="tanh")))
        return x

class VladGPT(nn.Module):
    def __init__(self,vocab,width=192,heads=6,layers=6,length=256,dropout=0.1):
        super().__init__()
        if width%heads:raise ValueError("width must divide heads")
        self.length=length;self.embed=nn.Embedding(vocab,width);self.pos=nn.Embedding(length,width)
        self.blocks=nn.ModuleList([CausalBlock(width,heads,dropout) for _ in range(layers)])
        self.norm=RMSNorm(width);self.lm_head=nn.Linear(width,vocab,bias=False)
        self.lm_head.weight=self.embed.weight
    def forward(self,ids):
        t=ids.shape[1]
        if t>self.length:raise ValueError("sequence exceeds context")
        x=self.embed(ids)+self.pos(torch.arange(t,device=ids.device))
        for block in self.blocks:x=block(x)
        return self.lm_head(self.norm(x))

def encode_file(path,tok):
    # BPE is trained per line: avoid quadratic encoding of the entire corpus.
    # Preserve newlines, which are not part of any learned merge.
    ids=[]
    with Path(path).open(encoding="utf-8") as f:
        for i,line in enumerate(f,1):
            ids.extend(tok.encode(line))
            if i%1000==0: print("Encoded lines",i,flush=True)
    return torch.tensor(ids,dtype=torch.long)

def batches(data,length,batch,device):
    starts=torch.randint(0,len(data)-length-1,(batch,))
    x=torch.stack([data[i:i+length] for i in starts]).to(device)
    y=torch.stack([data[i+1:i+length+1] for i in starts]).to(device)
    return x,y

def evaluate(model,data,length,batch,device,rounds=8):
    model.eval();losses=[]
    generator=torch.Generator().manual_seed(12345)
    with torch.no_grad():
        for _ in range(rounds):
            starts=torch.randint(0,len(data)-length-1,(batch,),generator=generator)
            x=torch.stack([data[i:i+length] for i in starts]).to(device)
            y=torch.stack([data[i+1:i+length+1] for i in starts]).to(device)
            losses.append(F.cross_entropy(model(x).reshape(-1,model.lm_head.out_features),y.reshape(-1)).item())
    model.train();return sum(losses)/len(losses)

def atomic_save(value, path):
    tmp = path.with_suffix(path.suffix + ".tmp")
    torch.save(value, tmp)
    tmp.replace(path)


def main():
    p=argparse.ArgumentParser()
    p.add_argument("--train",default="model/v2/data/train.txt");p.add_argument("--valid",default="model/v2/data/valid.txt")
    p.add_argument("--out",default="model/v2/checkpoint.pt");p.add_argument("--tokenizer",default="model/v2/tokenizer.json")
    p.add_argument("--steps",type=int,default=5000);p.add_argument("--width",type=int,default=192)
    p.add_argument("--heads",type=int,default=6);p.add_argument("--layers",type=int,default=6)
    p.add_argument("--length",type=int,default=256);p.add_argument("--batch",type=int,default=16)
    p.add_argument("--vocab-size",type=int,default=2048);p.add_argument("--dropout",type=float,default=.1)
    p.add_argument("--accumulation",type=int,default=1)
    p.add_argument("--precision",choices=["auto","fp32","fp16","bf16"],default="auto")
    p.add_argument("--lr",type=float,default=3e-4);p.add_argument("--seed",type=int,default=42);p.add_argument("--resume",action="store_true")
    p.add_argument("--save-every",type=int,default=1000,help="validate and checkpoint every N steps")
    p.add_argument("--tokenizer-chars",type=int,default=100000,help="maximum training characters used to learn BPE merges")
    a=p.parse_args()
    if min(a.steps,a.width,a.heads,a.layers,a.length,a.batch,a.vocab_size,a.accumulation,a.save_every,a.tokenizer_chars)<1: p.error("all dimensions and save-every must be positive")
    random.seed(a.seed);torch.manual_seed(a.seed)
    train_text=Path(a.train).read_text(encoding="utf-8")
    # Never retrain a tokenizer when resuming: token IDs must retain their meaning.
    import hashlib
    out=Path(a.out); last_path=out.with_suffix(".last.pt")
    if a.resume:
        if not last_path.exists() or not Path(a.tokenizer).exists():
            raise SystemExit("Resume requires both last checkpoint and original tokenizer")
        previous=torch.load(last_path,map_location="cpu",weights_only=True)
        tok=ByteBPE.load(a.tokenizer)
        digest=hashlib.sha256(Path(a.tokenizer).read_bytes()).hexdigest()
        if previous.get("tokenizer_sha256")!=digest:
            raise SystemExit("Tokenizer fingerprint missing or different; refusing unsafe resume")
    else:
        if not train_text.strip(): raise SystemExit("Training corpus is empty")
        sample=train_text[:a.tokenizer_chars]
        print(json.dumps({"tokenizer_training_chars":len(sample),"tokenizer_target_vocab":a.vocab_size}),flush=True)
        tok=ByteBPE().train(sample,a.vocab_size)
        tok.save(a.tokenizer)
        digest=hashlib.sha256(Path(a.tokenizer).read_bytes()).hexdigest()
    print("Tokenizer ready; encoding corpus",flush=True)
    train=encode_file(a.train,tok);valid=encode_file(a.valid,tok)
    if len(train)<a.length+2 or len(valid)<a.length+2:raise SystemExit("train/validation data too small for selected context length")
    device="cuda" if torch.cuda.is_available() else "cpu"
    if device=="cpu":
        torch.set_num_threads(max(1,min(4,torch.get_num_threads())))
        torch.set_num_interop_threads(1)
    cfg=dict(vocab=tok.vocab_size,width=a.width,heads=a.heads,layers=a.layers,length=a.length,dropout=a.dropout)
    model=VladGPT(**cfg).to(device)
    optimizer=torch.optim.AdamW(model.parameters(),lr=a.lr,weight_decay=.1,betas=(.9,.95))
    out=Path(a.out);out.parent.mkdir(parents=True,exist_ok=True)
    last_path=out.with_suffix(".last.pt")
    start_step=0;best=float("inf");stale=0;patience=5
    if a.resume and last_path.exists():
        previous=torch.load(last_path,map_location="cpu",weights_only=True)
        if previous["config"]!=cfg:raise ValueError("resume config differs from checkpoint")
        model.load_state_dict(previous["state"]);optimizer.load_state_dict(previous["optimizer"])
        start_step=int(previous["step"]);best=float(previous.get("best_val",float("inf")));stale=int(previous.get("stale",0))
        print("Resuming from step",start_step,"best validation",best,flush=True)
    # Prefer BF16 on supported CUDA hardware; CPU remains FP32.
    precision=a.precision
    if precision=="auto":
        precision=("bf16" if torch.cuda.is_bf16_supported() else "fp16") if device=="cuda" else "fp32"
    if device!="cuda" and precision!="fp32":
        raise SystemExit("FP16/BF16 training requires CUDA; use --precision fp32")
    if precision=="bf16" and not torch.cuda.is_bf16_supported():
        raise SystemExit("This GPU does not support BF16; use --precision fp16")
    amp_dtype=torch.bfloat16 if precision=="bf16" else torch.float16
    scaler=torch.amp.GradScaler("cuda",enabled=device=="cuda" and precision=="fp16")
    total=sum(x.numel() for x in model.parameters())
    print(json.dumps({"device":device,"precision":precision,"effective_batch":a.batch*a.accumulation,"parameters":total,"vocab":tok.vocab_size,"train_tokens":len(train),"valid_tokens":len(valid)}),flush=True)
    metrics=out.with_suffix(".metrics.jsonl")
    if start_step>=a.steps:
        print("Checkpoint already reached target; nothing to train",flush=True)
        return
    if stale>=patience:
        print("Early stopping: persistent validation patience exhausted; manual intervention required",flush=True)
        return
    if device=="cuda": torch.cuda.synchronize()
    window_start=time.perf_counter(); window_step=start_step
    for step in range(start_step+1,a.steps+1):
        # Avoid replaying batches after a CI restart.
        torch.manual_seed((a.seed + step) % (2**63 - 1))
        # Global schedule across resumed CI runs.
        lr=a.lr*min(step/200,1.0)*max(0.1, 0.5*(1+math.cos(math.pi*min(step/50000,1.0))))
        for group in optimizer.param_groups:group["lr"]=lr
        optimizer.zero_grad(set_to_none=True)
        loss_sum=torch.zeros((),device=device)
        for _ in range(a.accumulation):
            x,y=batches(train,a.length,a.batch,device)
            with torch.autocast(device_type="cuda",dtype=amp_dtype,enabled=device=="cuda" and precision!="fp32"):
                loss=F.cross_entropy(model(x).reshape(-1,tok.vocab_size),y.reshape(-1))
            loss_sum+=loss.detach()
            scaler.scale(loss/a.accumulation).backward()
        loss=loss_sum/a.accumulation
        if not torch.isfinite(loss).item():
            raise RuntimeError(f"Non-finite training loss at step {step}; checkpoint preserved")
        scaler.unscale_(optimizer)
        torch.nn.utils.clip_grad_norm_(model.parameters(),1.0,error_if_nonfinite=True)
        scaler.step(optimizer);scaler.update()
        if step%a.save_every==0 or step==a.steps:
            if device=="cuda": torch.cuda.synchronize()
            elapsed=max(time.perf_counter()-window_start,1e-9)
            tokens_per_sec=(step-window_step)*a.batch*a.length*a.accumulation/elapsed
            val=evaluate(model,valid,a.length,a.batch,device)
            if not math.isfinite(val):
                raise RuntimeError(f"Non-finite validation loss at step {step}; checkpoint preserved")
            row={"tokens_per_sec":round(tokens_per_sec,1),"precision":precision,"step":step,"train_loss":float(loss.item()),"val_loss":val,"perplexity":math.exp(min(val,20)),"lr":lr,"best":val<best}
            if val<best-0.01:
                stale=0
            else:
                stale+=1
            if val<best:
                best=val
                atomic_save({"config":cfg,"state":model.state_dict(),"step":step,"best_val":best,"tokenizer":a.tokenizer,"tokenizer_sha256":digest},out)
            atomic_save({"config":cfg,"state":model.state_dict(),"optimizer":optimizer.state_dict(),"step":step,"best_val":best,"stale":stale,"tokenizer_sha256":digest},last_path)
            with metrics.open("a",encoding="utf-8") as f:f.write(json.dumps(row)+"\n")
            print(json.dumps(row),flush=True)
            if device=="cuda": torch.cuda.synchronize()
            window_start=time.perf_counter(); window_step=step
            if stale>=patience:
                print("Early stopping: validation loss has not improved",flush=True)
                break
    print("best_validation_loss",best,"checkpoint",out)
if __name__=="__main__":main()
