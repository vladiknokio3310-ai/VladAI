import argparse, json, pathlib, subprocess, sys, time, urllib.request, urllib.parse
ROOT = pathlib.Path(__file__).resolve().parent
API = "https://ru.wikipedia.org/w/api.php"

def fetch():
    params = urllib.parse.urlencode(dict(action="query", format="json", generator="random", grnnamespace=0, grnlimit=10, prop="extracts|info", explaintext=1, exintro=1, exchars=4000, inprop="url"))
    req = urllib.request.Request(API+"?"+params, headers={"User-Agent":"VladAI-LearningPrototype/0.1"})
    with urllib.request.urlopen(req, timeout=30) as r:
        data=json.load(r)
    if "error" in data: raise RuntimeError(str(data["error"]))
    return data.get("query",{}).get("pages",{}).values()

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--batches",type=int,default=10)
    p.add_argument("--steps",type=int,default=2000)
    p.add_argument("--collect-only",action="store_true")
    a=p.parse_args()
    if a.batches<1 or a.steps<1: p.error("positive values required")
    corpus=ROOT/"corpus.txt"
    sources=ROOT/"sources.jsonl"
    seen=set()
    if sources.exists():
        for line in sources.read_text(encoding="utf-8").splitlines():
            try: seen.add(json.loads(line)["url"])
            except (ValueError,KeyError): pass
    for i in range(a.batches):
        pages=fetch()
        with corpus.open("a",encoding="utf-8") as out, sources.open("a",encoding="utf-8") as src:
            for page in pages:
                url=page.get("fullurl")
                body=page.get("extract","").strip()
                if not url or url in seen or len(body)<100: continue
                title=page.get("title","")
                out.write("\n"+title+"\n"+body+"\n")
                src.write(json.dumps(dict(title=title,url=url,license="CC BY-SA"),ensure_ascii=False)+"\n")
                seen.add(url)
        print("Batch",i+1,"/",a.batches,"sources",len(seen),flush=True)
        if i+1<a.batches: time.sleep(2)
    if not a.collect_only:
        subprocess.run([sys.executable,str(ROOT/"train.py"),"--text",str(corpus),"--out",str(ROOT/"checkpoint.pt"),"--steps",str(a.steps)],check=True)
if __name__=="__main__": main()
