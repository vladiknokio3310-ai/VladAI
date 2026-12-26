"""Run local text generation from a VladAI v2 checkpoint."""
import argparse,torch
from tokenizer import ByteBPE
from train import VladGPT

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--checkpoint",default="model/v2/checkpoint.pt")
    p.add_argument("--tokenizer",default="model/v2/tokenizer.json")
    p.add_argument("--prompt",default="<|user|>\nПривет!\n<|assistant|>\n")
    p.add_argument("--max-new-tokens",type=int,default=120)
    p.add_argument("--temperature",type=float,default=.8)
    p.add_argument("--top-k",type=int,default=40)
    a=p.parse_args()
    ck=torch.load(a.checkpoint,map_location="cpu",weights_only=True)
    tok=ByteBPE.load(a.tokenizer)
    model=VladGPT(**ck["config"]);model.load_state_dict(ck["state"]);model.eval()
    ids=tok.encode(a.prompt)
    torch.manual_seed(42)
    for _ in range(a.max_new_tokens):
        x=torch.tensor([ids[-ck["config"]["length"]:]],dtype=torch.long)
        with torch.no_grad(): logits=model(x)[0,-1]/max(a.temperature,.05)
        if a.top_k>0 and a.top_k<logits.numel():
            threshold=torch.topk(logits,a.top_k).values[-1]
            logits=logits.masked_fill(logits<threshold,float("-inf"))
        nxt=int(torch.multinomial(torch.softmax(logits,dim=-1),1).item())
        ids.append(nxt)
        text=tok.decode(ids)
        if "<|end|>" in text[len(a.prompt):]:break
    print(tok.decode(ids)[len(a.prompt):].replace("<|end|>","").strip())
if __name__=="__main__":main()
