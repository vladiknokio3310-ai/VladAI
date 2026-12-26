import argparse,torch
from pathlib import Path
from tokenizer import ByteBPE
from train import VladGPT

def main():
    p=argparse.ArgumentParser();p.add_argument("--checkpoint",default="model/v2/checkpoint.pt");p.add_argument("--tokenizer",default="model/v2/tokenizer.json");a=p.parse_args()
    ck=torch.load(a.checkpoint,map_location="cpu",weights_only=True)
    tok=ByteBPE.load(a.tokenizer)
    model=VladGPT(**ck["config"]);model.load_state_dict(ck["state"]);model.eval()
    assert tok.vocab_size==ck["config"]["vocab"]
    samples=["Привет!","Объясни алгоритм простыми словами.","Напиши функцию Python."]
    with torch.no_grad():
        for prompt in samples:
            ids=tok.encode(prompt)
            x=torch.tensor([ids[-ck["config"]["length"]:]],dtype=torch.long)
            logits=model(x)
            assert torch.isfinite(logits).all()
            nxt=int(torch.argmax(logits[0,-1]).item())
            assert 0<=nxt<tok.vocab_size
            print("PASS",repr(prompt),"tokens",len(ids),"next",repr(tok.decode([nxt])))
    for s in ["Привет, мир!","Тест кириллицы и emoji 🚀","print('hello')"]:
        assert tok.decode(tok.encode(s))==s
    print("PASS: BPE round-trip, checkpoint load, finite forward")
if __name__=="__main__":main()
