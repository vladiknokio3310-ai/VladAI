"""Deterministic byte-level BPE tokenizer. IDs 0..255 are UTF-8 bytes."""
import json
from collections import Counter
from pathlib import Path

class ByteBPE:
    def __init__(self, merges=None):
        self.merges=list(merges or [])
        self.ranks={tuple(pair):i for i,pair in enumerate(self.merges)}
        self.tokens=[bytes([i]) for i in range(256)]
        for a,b in self.merges:
            self.tokens.append(self.tokens[a]+self.tokens[b])

    @property
    def vocab_size(self): return len(self.tokens)

    def train(self, text, vocab_size=2048, min_frequency=2):
        if vocab_size<256: raise ValueError("vocab_size must be >=256")
        words=[list(x.encode("utf-8")) for x in text.splitlines() if x]
        while self.vocab_size<vocab_size:
            counts=Counter()
            for word in words:
                counts.update(zip(word,word[1:]))
            if not counts: break
            pair,freq=max(counts.items(),key=lambda x:(x[1],x[0]))
            if freq<min_frequency: break
            new_id=self.vocab_size
            self.merges.append(pair)
            self.tokens.append(self.tokens[pair[0]]+self.tokens[pair[1]])
            self.ranks[pair]=len(self.merges)-1
            merged=[]
            for word in words:
                out=[]; i=0
                while i<len(word):
                    if i+1<len(word) and (word[i],word[i+1])==pair:
                        out.append(new_id); i+=2
                    else: out.append(word[i]); i+=1
                merged.append(out)
            words=merged
        return self

    def encode(self,text):
        ids=list(text.encode("utf-8"))
        while len(ids)>1:
            best=None; best_rank=None
            for i in range(len(ids)-1):
                rank=self.ranks.get((ids[i],ids[i+1]))
                if rank is not None and (best_rank is None or rank<best_rank):
                    best=i; best_rank=rank
            if best is None: break
            a,b=ids[best],ids[best+1]
            ids[best:best+2]=[256+best_rank]
        return ids

    def decode(self,ids):
        return b"".join(self.tokens[i] for i in ids if 0<=i<len(self.tokens)).decode("utf-8",errors="replace")

    def save(self,path):
        Path(path).parent.mkdir(parents=True,exist_ok=True)
        Path(path).write_text(json.dumps({"format":"byte-bpe-v1","merges":self.merges},separators=(",",":")),encoding="utf-8")

    @classmethod
    def load(cls,path):
        obj=json.loads(Path(path).read_text(encoding="utf-8"))
        if obj.get("format")!="byte-bpe-v1": raise ValueError("unsupported tokenizer format")
        return cls(obj["merges"])

if __name__=="__main__":
    import argparse
    p=argparse.ArgumentParser();p.add_argument("--text",required=True);p.add_argument("--out",required=True);p.add_argument("--vocab-size",type=int,default=2048);a=p.parse_args()
    tok=ByteBPE().train(Path(a.text).read_text(encoding="utf-8"),a.vocab_size)
    tok.save(a.out); print("vocab_size",tok.vocab_size)
