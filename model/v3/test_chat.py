"""Smoke-test the trained VladAI checkpoint (not a chat-quality benchmark)."""
import argparse
from pathlib import Path
import torch
import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'v2'))
from train import VladGPT
from tokenizer import ByteBPE

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--checkpoint",default="model/v3/checkpoint.pt")
    p.add_argument("--tokenizer",default="model/v3/tokenizer.json")
    p.add_argument("--tokens",type=int,default=80)
    a=p.parse_args()
    device="cuda" if torch.cuda.is_available() else "cpu"
    ck=torch.load(a.checkpoint,map_location="cpu",weights_only=True)
    tok=ByteBPE.load(a.tokenizer)
    model=VladGPT(**ck["config"])
    model.load_state_dict(ck["state"])
    model.to(device).eval()
    print("Checkpoint step:",ck.get("step"),"device:",device,flush=True)
    torch.manual_seed(42)
    questions=["Привет! Как дела?","Сколько будет 2 + 2?","Что такое Python?","Напиши короткий пример на Python, который выводит приветствие."]
    with torch.inference_mode():
        for q in questions:
            ids=tok.encode("Ты: "+q+"\nVladAI: ")
            generated=[]
            for _ in range(a.tokens):
                x=torch.tensor([ids[-model.length:]],dtype=torch.long,device=device)
                logits=model(x)[0,-1].float()
                vals,inds=torch.topk(logits/0.8,min(40,logits.numel()))
                nxt=inds[torch.multinomial(torch.softmax(vals,dim=-1),1)].item()
                ids.append(nxt);generated.append(nxt)
                if "\nТы:" in tok.decode(generated): break
            print("\nВопрос:",q,"\nОтвет:",tok.decode(generated).split("\nТы:")[0].strip(),flush=True)
if __name__=="__main__":main()
