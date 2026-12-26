"""Prepare instruction conversations as causal-LM text with leakage-safe split."""
import argparse,json,random
from pathlib import Path

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--input",default="model/v2/data/instructions.jsonl")
    p.add_argument("--train",default="model/v2/data/train.txt")
    p.add_argument("--valid",default="model/v2/data/valid.txt")
    p.add_argument("--seed",type=int,default=42)
    a=p.parse_args()
    rows=[]
    for n,line in enumerate(Path(a.input).read_text(encoding="utf-8").splitlines(),1):
        if not line.strip(): continue
        item=json.loads(line)
        instruction=str(item.get("instruction","")).strip()
        answer=str(item.get("answer","")).strip()
        context=str(item.get("context","")).strip()
        if not instruction or not answer: raise ValueError(f"empty instruction/answer at line {n}")
        text="<|user|>\n"+(context+"\n" if context else "")+instruction+"\n<|assistant|>\n"+answer+"\n<|end|>\n"
        rows.append(text)
    if len(rows)<10: raise SystemExit("Need at least 10 instruction examples")
    random.Random(a.seed).shuffle(rows)
    cut=max(1,int(len(rows)*0.9))
    for path,data in ((a.train,rows[:cut]),(a.valid,rows[cut:])):
        Path(path).parent.mkdir(parents=True,exist_ok=True)
        Path(path).write_text("\n".join(data),encoding="utf-8")
    print(f"examples={len(rows)} train={cut} validation={len(rows)-cut}")
if __name__=="__main__": main()
