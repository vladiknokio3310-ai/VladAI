"""Collect topical Russian Wikipedia material with a source ledger.
This collects text only; it does not itself update model weights.
"""
import argparse,json,pathlib,time,urllib.request,urllib.parse
ROOT=pathlib.Path(__file__).resolve().parent
API="https://ru.wikipedia.org/w/api.php"
TOPICS=[
 "программирование Python основы","язык программирования Java","разработка Android приложений",
 "алгоритмы и структуры данных","машинное обучение нейронные сети","обработка естественного языка",
 "линейная алгебра математика","теория вероятностей статистика","компьютерные сети интернет",
 "базы данных SQL","операционные системы Linux","компьютерная безопасность основы",
 "физика электричество магнетизм","научный метод исследование","компьютерная графика"
]
def fetch(topic):
    params=urllib.parse.urlencode(dict(action="query",format="json",generator="search",gsrsearch=topic,gsrnamespace=0,gsrlimit=10,prop="extracts|info",explaintext=1,exintro=1,exchars=5000,inprop="url"))
    req=urllib.request.Request(API+"?"+params,headers={"User-Agent":"VladAI-LearningPrototype/0.2 (educational research)"})
    with urllib.request.urlopen(req,timeout=30) as response:
        data=json.load(response)
    if "error" in data: raise RuntimeError(str(data["error"]))
    return data.get("query",{}).get("pages",{}).values()
def main():
    p=argparse.ArgumentParser()
    p.add_argument("--batches",type=int,default=10)
    p.add_argument("--steps",type=int,default=2000)
    p.add_argument("--collect-only",action="store_true")
    a=p.parse_args()
    if a.batches<1 or a.steps<1:p.error("positive values required")
    corpus=ROOT/"corpus.txt"; ledger=ROOT/"sources.jsonl"
    seen=set()
    if ledger.exists():
        for line in ledger.read_text(encoding="utf-8").splitlines():
            try:seen.add(json.loads(line)["url"])
            except (ValueError,KeyError):pass
    total=0
    for i in range(a.batches):
        topic=TOPICS[i%len(TOPICS)]
        pages=fetch(topic); added=0
        with corpus.open("a",encoding="utf-8") as out,ledger.open("a",encoding="utf-8") as src:
            for page in pages:
                url=page.get("fullurl");body=page.get("extract","").strip()
                if not url or url in seen or len(body)<180:continue
                title=page.get("title","")
                out.write("\n\nТЕМА: "+topic+"\nСТАТЬЯ: "+title+"\n"+body+"\n")
                src.write(json.dumps(dict(title=title,url=url,topic=topic,license="CC BY-SA; verify article attribution"),ensure_ascii=False)+"\n")
                seen.add(url);added+=1;total+=1
        print(f"Batch {i+1}/{a.batches}: {topic}; added={added}; total_new={total}",flush=True)
        if i+1<a.batches:time.sleep(1.2)
    if not corpus.exists() or corpus.stat().st_size<2048:
        raise SystemExit("Corpus too small: no model training was started")
    print("Corpus bytes:",corpus.stat().st_size,"unique sources:",len(seen),flush=True)
if __name__=="__main__":main()
