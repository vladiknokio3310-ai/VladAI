"""Build a mixed Russian pretraining + instruction corpus with a deterministic split."""
import argparse,json,random
from pathlib import Path

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--input",default="model/v2/data/instructions.jsonl")
    p.add_argument("--base-corpus",nargs="*",default=["model/foundation_ru.txt","model/corpus.txt"])
    p.add_argument("--train",default="model/v2/data/train.txt")
    p.add_argument("--valid",default="model/v2/data/valid.txt")
    p.add_argument("--seed",type=int,default=42)
    a=p.parse_args()
    docs=[]
    for source in a.base_corpus:
        path=Path(source)
        if not path.exists():continue
        raw=path.read_text(encoding="utf-8")
        paragraphs=[x.strip() for x in raw.split("\n\n") if len(x.strip())>=80]
        docs.extend("<|text|>\n"+x+"\n<|end|>\n" for x in paragraphs)
    instructions=[]
    for n,line in enumerate(Path(a.input).read_text(encoding="utf-8").splitlines(),1):
        if not line.strip():continue
        item=json.loads(line)
        instruction=str(item.get("instruction","")).strip()
        answer=str(item.get("answer","")).strip()
        context=str(item.get("context","")).strip()
        if not instruction or not answer:raise ValueError(f"empty instruction/answer at line {n}")
        instructions.append("<|user|>\n"+(context+"\n" if context else "")+instruction+"\n<|assistant|>\n"+answer+"\n<|end|>\n")
    if len(instructions)<10:raise SystemExit("Need at least 10 instruction examples")
    # Split each source family independently to ensure validation has both prose and Q&A.
    rng=random.Random(a.seed);rng.shuffle(docs);rng.shuffle(instructions)
    def split(items):
        if len(items)<2:return items,[]
        cut=max(1,int(len(items)*.9));return items[:cut],items[cut:]
    train_docs,valid_docs=split(docs);train_inst,valid_inst=split(instructions)
    train_rows=train_docs+train_inst;valid_rows=valid_docs+valid_inst
    rng.shuffle(train_rows);rng.shuffle(valid_rows)
    for path,data in ((a.train,train_rows),(a.valid,valid_rows)):
        Path(path).parent.mkdir(parents=True,exist_ok=True)
        Path(path).write_text("\n".join(data),encoding="utf-8")
    print(json.dumps({"base_documents":len(docs),"instructions":len(instructions),"train_examples":len(train_rows),"validation_examples":len(valid_rows)},ensure_ascii=False))
if __name__=="__main__":main()
