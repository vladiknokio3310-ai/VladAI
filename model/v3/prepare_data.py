"""Build Russian instruction pairs from OpenAssistant OASST1 (Apache-2.0).
Run with: pip install datasets; python model/v3/prepare_data.py
Only approved, non-deleted direct prompt/reply pairs; split by conversation.
"""
import argparse, hashlib
from pathlib import Path
from datasets import load_dataset

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--out",default="model/v3/data")
    a=p.parse_args()
    ds=load_dataset("OpenAssistant/oasst1",split="train")
    rows={r["message_id"]:r for r in ds}
    splits={"train":[], "valid":[]}
    seen=set()
    for r in rows.values():
        if r.get("role")!="assistant" or r.get("lang")!="ru" or r.get("deleted") or r.get("review_result") is False:
            continue
        parent=rows.get(r.get("parent_id"))
        if not parent or parent.get("role")!="prompter" or parent.get("lang")!="ru" or parent.get("deleted") or parent.get("review_result") is False:
            continue
        q=" ".join((parent.get("text") or "").split())
        ans=" ".join((r.get("text") or "").split())
        if not q or not ans or len(q)+len(ans)>6000: continue
        pair=(q,ans)
        if pair in seen: continue
        seen.add(pair)
        root=r
        visited=set()
        while root.get("parent_id") in rows and root["message_id"] not in visited:
            visited.add(root["message_id"])
            root=rows[root["parent_id"]]
        group=str(root["message_id"])
        bucket=int(hashlib.sha256(group.encode()).hexdigest()[:8],16)%100
        splits["valid" if bucket<10 else "train"].append("Ты: "+q+"\nVladAI: "+ans)
    if len(splits["train"])<20 or len(splits["valid"])<10:
        raise SystemExit("Too few Russian pairs; no files written")
    out=Path(a.out);out.mkdir(parents=True,exist_ok=True)
    for name,items in splits.items():
        (out/(name+".txt")).write_text("\n\n".join(items)+"\n",encoding="utf-8")
        print(name,len(items),"pairs",flush=True)
if __name__=="__main__": main()
