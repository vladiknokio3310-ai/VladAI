"""Local GPT / DeepSeek design council. Run: python council/server.py
Set OPENAI_API_KEY and DEEPSEEK_API_KEY in the server environment.
Optional OPENAI_MODEL, DEEPSEEK_MODEL. Binds only to localhost.
"""
import json
import os
import urllib.request
import urllib.error
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

HTML = """<!doctype html><html lang="ru"><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>VladAI Council</title><style>
body{font:16px system-ui;max-width:760px;margin:32px auto;padding:0 16px;background:#141923;color:#edf2ff}
textarea,input,button{font:inherit;padding:10px;border-radius:8px}textarea{width:95%;height:100px}button{cursor:pointer;background:#79a5ff;border:0}pre{white-space:pre-wrap;overflow-wrap:anywhere;background:#222b3c;padding:14px;border-radius:8px}label{display:block;margin:12px 0}
</style><h1>VladAI Council</h1><p>GPT и DeepSeek обсуждают улучшения. Запросы к API платные. Ключи задаются на сервере.</p>
<label>Задача<textarea id="task">Предложите конкретные улучшения собственной нейросети VladAI: обучение с нуля, качество и скорость. Не выдумывайте состояние репозитория.</textarea></label>
<label>Раунды (1–3) <input id="rounds" type="number" min="1" max="3" value="1"></label>
<button id="go">Запустить обсуждение</button><pre id="out">Готово к запуску.</pre>
<script>
document.getElementById('go').onclick=async()=>{
const b=document.getElementById('go'),o=document.getElementById('out');b.disabled=true;o.textContent='Обсуждение идёт…';
try{const r=await fetch('/run',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({task:document.getElementById('task').value,rounds:Number(document.getElementById('rounds').value)})});const j=await r.json();o.textContent=j.error||j.transcript.map(x=>x.name+'\\n'+x.text).join('\\n\\n');}catch(e){o.textContent=String(e)}finally{b.disabled=false}
};
</script></html>"""

def ask(provider, messages):
    if provider == "GPT":
        key = os.environ.get("OPENAI_API_KEY")
        url = "https://api.openai.com/v1/chat/completions"
        model = os.environ.get("OPENAI_MODEL", "gpt-4o")
    else:
        key = os.environ.get("DEEPSEEK_API_KEY")
        url = "https://api.deepseek.com/chat/completions"
        model = os.environ.get("DEEPSEEK_MODEL", "deepseek-chat")
    if not key:
        raise ValueError("Missing API key for " + provider)
    payload = json.dumps({"model": model, "messages": messages, "max_tokens": 1200}).encode()
    req = urllib.request.Request(url, data=payload, headers={
        "Authorization": "Bearer " + key, "Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(req, timeout=90) as response:
            result = json.load(response)
    except urllib.error.HTTPError as e:
        raise ValueError(provider + " API HTTP " + str(e.code)) from None
    return result["choices"][0]["message"]["content"] or ""

def run(task, rounds):
    transcript = []
    context = "Project: VladAI, own neural network and Android app. No repository files supplied; distinguish assumptions from facts. Propose practical changes, not claims of completed work."
    for i in range(rounds):
        for name in ("GPT", "DeepSeek"):
            history = "\\n".join(x["name"] + ": " + x["text"] for x in transcript)
            prompt = task + "\\nPrevious discussion:\\n" + history
            if name == "GPT" and i:
                prompt += "\\nReview objections and refine the plan."
            if name == "DeepSeek":
                prompt += "\\nCritique the proposal and suggest improvements."
            answer = ask(name, [{"role": "system", "content": context}, {"role": "user", "content": prompt}])
            transcript.append({"name": name, "text": answer})
    return transcript

class Handler(BaseHTTPRequestHandler):
    def send(self, code, body, mime):
        self.send_response(code)
        self.send_header("Content-Type", mime)
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)
    def do_GET(self):
        if self.path != "/":
            return self.send(404, b"Not found", "text/plain")
        self.send(200, HTML.encode(), "text/html; charset=utf-8")
    def do_POST(self):
        if self.path != "/run":
            return self.send(404, b"Not found", "text/plain")
        # Reject cross-origin browser requests to this local service.
        origin = self.headers.get("Origin")
        if origin and origin not in ("http://127.0.0.1:8765", "http://localhost:8765"):
            return self.send(403, b"Forbidden", "text/plain")
        try:
            n = int(self.headers.get("Content-Length", "0"))
            if not 0 < n <= 12000:
                raise ValueError("Invalid request size")
            data = json.loads(self.rfile.read(n))
            task = str(data.get("task", "")).strip()
            rounds = int(data.get("rounds", 1))
            if not task or not 1 <= rounds <= 3:
                raise ValueError("Enter task and 1–3 rounds")
            transcript = run(task, rounds)
            with open("council-log.jsonl", "a", encoding="utf-8") as f:
                f.write(json.dumps({"task": task, "transcript": transcript}, ensure_ascii=False) + "\\n")
            result = {"transcript": transcript}
            code = 200
        except (ValueError, KeyError, OSError, TypeError) as e:
            result, code = {"error": str(e)}, 400
        self.send(code, json.dumps(result, ensure_ascii=False).encode(), "application/json; charset=utf-8")

if __name__ == "__main__":
    print("Open http://127.0.0.1:8765")
    ThreadingHTTPServer(("127.0.0.1", 8765), Handler).serve_forever()
