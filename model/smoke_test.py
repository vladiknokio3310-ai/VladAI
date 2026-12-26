"""CPU smoke test for a trained VladLM checkpoint."""
import argparse, math, torch
from train import VladLM

def main():
    p=argparse.ArgumentParser()
    p.add_argument("checkpoint")
    p.add_argument("--tokens",type=int,default=80)
    a=p.parse_args()
    ck=torch.load(a.checkpoint,map_location="cpu",weights_only=True)
    model=VladLM(**ck["config"])
    model.load_state_dict(ck["state"])
    model.eval()
    assert len(ck["chars"])==ck["config"]["vocab"],"vocabulary/config mismatch"
    assert all(torch.isfinite(t).all().item() for t in model.state_dict().values() if t.is_floating_point()),"non-finite model weight"
    lookup={c:i for i,c in enumerate(ck["chars"])}
    prompts=["Вопрос: Что такое алгоритм?\nОтвет:","Вопрос: Что такое Python?\nОтвет:","Привет"]
    with torch.no_grad():
        for prompt in prompts:
            ids=[lookup.get(ch,0) for ch in prompt]
            out=model.generate(torch.tensor([ids]),a.tokens,temperature=0.8,top_k=30)[0].tolist()
            text="".join(ck["chars"][i] for i in out)
            generated=text[len(prompt):]
            assert generated.strip(),"empty generation"
            assert all(ch in ck["chars"] for ch in generated)
            print("\nPROMPT:",prompt,"\nSAMPLE:",generated[:500])
    print("\nPASS: checkpoint loads on CPU and generates text")
if __name__=="__main__":main()
